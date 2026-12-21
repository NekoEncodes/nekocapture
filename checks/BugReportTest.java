package com.fastcapnow.app;

import java.net.URI;
import java.net.URLDecoder;

public final class BugReportTest {
    public static void main(String[] args) throws Exception {
        String version="0.14-beta", optional="SM-Example & Android 17\nPhoto · Main + 1× #test?size=12";
        for (String details:new String[]{"",optional}) {
            URI uri=URI.create(BugReport.link(version,details));
            if (!"https".equals(uri.getScheme()) || !"nekocapture-reports.mildladle128.chatgpt.site".equals(uri.getHost()) ||
                    !"/".equals(uri.getPath()) || uri.getRawQuery()!=null)
                throw new AssertionError("Wrong destination");
            String[] values=uri.getRawFragment().split("&");
            if (!values[0].equals("v="+version) || values.length!=(details.isEmpty()?1:2))
                throw new AssertionError("Unexpected fields");
            if (!details.isEmpty() && !URLDecoder.decode(values[1],"UTF-8").equals("setup="+details))
                throw new AssertionError("Failed optional details round trip");
        }
        System.out.println("Report privacy and encoding checks passed");
    }
}
