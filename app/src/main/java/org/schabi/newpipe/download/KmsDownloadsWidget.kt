package org.schabi.newpipe.download

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import android.util.Log
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.preference.PreferenceManager
import org.schabi.newpipe.R
import org.schabi.newpipe.util.Localization

/** KMS : widget de l'écran d'accueil avec les dernières vidéos téléchargées. */
class KmsDownloadsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context, it)) }
        manager.notifyAppWidgetViewDataChanged(ids, R.id.kms_widget_list)
    }

    companion object {
        private const val PREF_OFFERED = "kms_downloads_widget_offered"

        private fun pageIntent(context: Context) = Intent(context, KmsDownloadsActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private fun build(context: Context, id: Int): RemoteViews {
            val immutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            // les lignes ajoutent la vidéo touchée : cet intent doit pouvoir être complété
            val mutable = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val service = Intent(context, KmsDownloadsWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            service.data = Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME))
            return RemoteViews(context.packageName, R.layout.kms_widget_downloads).apply {
                setRemoteAdapter(R.id.kms_widget_list, service)
                setEmptyView(R.id.kms_widget_list, R.id.kms_widget_empty)
                val page = PendingIntent.getActivity(context, 0, pageIntent(context), immutable)
                setOnClickPendingIntent(R.id.kms_widget_header, page)
                setOnClickPendingIntent(R.id.kms_widget_empty, page)
                setPendingIntentTemplate(
                    R.id.kms_widget_list,
                    PendingIntent.getActivity(context, 1, pageIntent(context), mutable)
                )
            }
        }

        private fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
            ?.getAppWidgetIds(ComponentName(context, KmsDownloadsWidget::class.java)) ?: IntArray(0)

        /** À appeler quand une vidéo est ajoutée, supprimée ou rangée ailleurs. */
        @JvmStatic
        fun refresh(context: Context) {
            val ids = ids(context)
            if (ids.isNotEmpty()) {
                AppWidgetManager.getInstance(context).notifyAppWidgetViewDataChanged(ids, R.id.kms_widget_list)
            }
        }

        /** Demande au téléphone d'ajouter le widget (ou un raccourci) ; Android fait toujours confirmer. */
        fun pin(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = AppWidgetManager.getInstance(context)
                if (manager != null && manager.isRequestPinAppWidgetSupported &&
                    manager.requestPinAppWidget(ComponentName(context, KmsDownloadsWidget::class.java), null, null)
                ) {
                    return true
                }
            }
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
            val shortcut = ShortcutInfoCompat.Builder(context, "kms_downloads")
                .setShortLabel(context.getString(R.string.kms_dl_app_label))
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher_downloads))
                .setIntent(pageIntent(context))
                .build()
            return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }

        /** Une seule fois, à l'ouverture de KMS : propose de mettre le widget sur l'écran d'accueil. */
        @JvmStatic
        fun offerOnce(activity: Activity) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
            if (prefs.getBoolean(PREF_OFFERED, false)) return
            prefs.edit { putBoolean(PREF_OFFERED, true) }
            if (ids(activity).isNotEmpty() || !ShortcutManagerCompat.isRequestPinShortcutSupported(activity)) return
            AlertDialog.Builder(activity)
                .setTitle(R.string.kms_dl_title)
                .setMessage(R.string.kms_dl_offer)
                .setNegativeButton(R.string.kms_dl_offer_no, null)
                .setPositiveButton(R.string.kms_dl_offer_yes) { _, _ -> pin(activity) }
                .show()
        }
    }
}

class KmsDownloadsWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val context: Context) : RemoteViewsFactory {
        private var items: List<KmsDownloads.Item> = emptyList()

        override fun onCreate() = Unit
        override fun onDestroy() = Unit

        override fun onDataSetChanged() {
            items = try {
                KmsDownloads.loadForWidget(context).take(MAX)
            } catch (e: RuntimeException) {
                Log.e("KmsDownloadsWidget", "load", e)
                emptyList()
            }
        }

        override fun getCount() = items.size
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = items.getOrNull(position)?.key.hashCode().toLong()
        override fun hasStableIds() = true
        override fun getLoadingView(): RemoteViews? = null

        override fun getViewAt(position: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.kms_widget_download_item)
            val item = items.getOrNull(position) ?: return views
            val preview = KmsDownloads.preview(context, item)
            if (preview.bitmap != null) {
                views.setImageViewBitmap(R.id.kms_widget_thumb, rounded(preview.bitmap))
            } else {
                views.setImageViewResource(R.id.kms_widget_thumb, R.drawable.kms_widget_no_thumb)
            }
            views.setTextViewText(R.id.kms_widget_name, item.title)
            views.setTextViewText(
                R.id.kms_widget_meta,
                listOf(
                    if (preview.seconds > 0) Localization.getDurationString(preview.seconds) else "",
                    item.category ?: item.channel,
                    Formatter.formatShortFileSize(context, item.mission.length)
                ).filter { it.isNotEmpty() }.joinToString(" • ")
            )
            views.setOnClickFillInIntent(
                R.id.kms_widget_row, Intent().putExtra(KmsDownloadsActivity.EXTRA_PLAY, item.key)
            )
            return views
        }

        /** Image 16/9 recadrée au centre, avec des coins arrondis */
        private fun rounded(source: Bitmap): Bitmap {
            val out = createBitmap(WIDTH, HEIGHT)
            val scale = maxOf(WIDTH / source.width.toFloat(), HEIGHT / source.height.toFloat())
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate((WIDTH - source.width * scale) / 2f, (HEIGHT - source.height * scale) / 2f)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            paint.shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                .apply { setLocalMatrix(matrix) }
            Canvas(out).drawRoundRect(RectF(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat()), 20f, 20f, paint)
            return out
        }
    }

    private companion object {
        const val MAX = 30
        const val WIDTH = 256
        const val HEIGHT = 144
    }
}
