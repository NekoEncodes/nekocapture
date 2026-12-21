package com.fastcapnow.app;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

final class BugReport {
    static final String FORM="https://nekocapture-reports.mildladle128.chatgpt.site/";

    private BugReport() {}

    // Fragments stay out of the initial HTTP request. The form clears them after loading.
    static String link(String version,String details) {
        try {
            return FORM+"#v="+URLEncoder.encode(version,"UTF-8")+
                    (details.isEmpty() ? "" : "&setup="+URLEncoder.encode(details,"UTF-8"));
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
