package org.schabi.newpipe.views

import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import org.schabi.newpipe.R

/** KMS : ajoute à une rangée un bouton arrondi, comme ceux du menu de l'accueil. */
fun LinearLayout.addKmsChip(label: String, chosen: Boolean, action: () -> Unit): TextView {
    val d = resources.displayMetrics.density
    val chip = TextView(context).apply {
        text = label
        textSize = 14f
        maxLines = 1
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(AppCompatResources.getColorStateList(context, R.color.kms_chip_text))
        setBackgroundResource(R.drawable.kms_chip_bg)
        setPadding((14 * d).toInt(), (7 * d).toInt(), (14 * d).toInt(), (7 * d).toInt())
        isSelected = chosen
        setOnClickListener { action() }
    }
    val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    params.marginEnd = (8 * d).toInt()
    addView(chip, params)
    return chip
}
