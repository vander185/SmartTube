# ESSAI SEULEMENT (jamais dans l'appli publiée) : les vidéos viennent du faux serveur
p='app/src/main/java/org/schabi/newpipe/util/ExtractorHelper.java'; s=open(p).read()
a="Single.fromCallable(() -> StreamInfo.getInfo(NewPipe.getService(serviceId), url)));"; assert a in s
s=s.replace(a,"Single.fromCallable(() -> essai(serviceId, url)));")
i=s.index("    public static Single<StreamInfo> getStreamInfo("); 
s=s[:i]+'''    private static StreamInfo essai(final int serviceId, final String url) throws Exception {
        final String id = NewPipe.getService(serviceId).getStreamLHFactory().getId(url);
        final int n = Math.abs(id.hashCode()) % 4;
        final String base = "http://10.0.2.2:8123/r"
                + System.currentTimeMillis() + "/" + n + "/";
        final StreamInfo i = new StreamInfo(serviceId, url, url,
                org.schabi.newpipe.extractor.stream.StreamType.VIDEO_STREAM, id, id + " V" + n, 0);
        i.setDuration(n == 1 ? 60 : 240);
        i.setUploaderName("Essai");
        i.setHlsUrl(base + "master.m3u8?v=" + id);
        final java.util.List<org.schabi.newpipe.extractor.stream.VideoStream> l =
                new java.util.ArrayList<>();
        for (final String r : new String[]{"720p", "360p"}) {
            l.add(new org.schabi.newpipe.extractor.stream.VideoStream.Builder().setId(r)
                    .setContent(base + "f.mp4?v=" + id + r, true)
                    .setMediaFormat(org.schabi.newpipe.extractor.MediaFormat.MPEG_4)
                    .setIsVideoOnly(false).setResolution(r).build());
        }
        i.setVideoStreams(l);
        return i;
    }

'''+s[i:]
open(p,'w').write(s)
p='app/src/main/AndroidManifest.xml'; s=open(p).read(); s=s.replace('<application\n','<application\n        android:usesCleartextTraffic="true"\n',1); open(p,'w').write(s)
