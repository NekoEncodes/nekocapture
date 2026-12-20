package com.fastcapnow.app;

import java.net.URI;
import java.net.URLDecoder;

public final class BugReportTest {
    public static void main(String[] args) throws Exception {
        String version="0.8", optional="SM-Example & Android 17\nPhoto · Main + 1× #test?size=12";
        for (String details:new String[]{"",optional}) {
            URI url=URI.create(BugReport.link(version,details));
            if (!"https".equals(url.getScheme()) || !"github.com".equals(url.getHost()) ||
                    !"/NekoEncodes/nekocapture/issues/new".equals(url.getPath()) || url.getFragment()!=null)
                throw new AssertionError("Wrong issue destination");
            String[] params=url.getRawQuery().split("&");
            if (params.length!=2 || !params[1].startsWith("body=")) throw new AssertionError("Bad query");
            String body=URLDecoder.decode(params[1].substring(5),"UTF-8");
            if (!body.contains("nekoCapture "+version) || !body.contains("Steps to reproduce") ||
                    body.contains(optional)!=!details.isEmpty()) throw new AssertionError("Unexpected details");
        }
        System.out.println("Issue destination, encoding and opt-in checks passed");
    }
}
