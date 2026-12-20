package com.fastcapnow.app;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

final class BugReport {
    static final String NEW_ISSUE="https://github.com/NekoEncodes/nekocapture/issues/new";

    private BugReport() {}

    static String body(String version,String details) {
        return "## What happened?\n\n\n## Steps to reproduce\n1. \n2. \n\n"+
                "## What did you expect?\n\n\n## Setup\nnekoCapture "+version+
                (details.isEmpty() ? "" : "\n"+details);
    }

    static String link(String version,String details) {
        try {
            return NEW_ISSUE+"?title=%5BBug%5D%20&body="+
                    URLEncoder.encode(body(version,details),"UTF-8").replace("+","%20");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
