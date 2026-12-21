package com.fastcapnow.app;

import java.util.*;
import java.io.IOException;

public final class BugReportTest {
    public static void main(String[] args) throws Exception {
        String nonce="1234567890abcdef1234567890abcdef";
        String reporter="abcdef1234567890abcdef1234567890";
        String cookie="__Host-neko="+nonce;
        String client="__Host-reporter="+reporter;
        String token=BugReport.session(Collections.singletonMap("set-cookie",Arrays.asList(
                cookie+"; Secure", "other=ignored",client+"; HttpOnly")));
        if (!nonce.equals(token) || !BugReport.cookies(token).equals(cookie+"; "+client))
            throw new AssertionError("Unexpected session");
        for (String bad : new String[]{"",cookie+"extra","prefix"+cookie,"__Host-neko=invalid"}) {
            try {
                BugReport.session(Collections.singletonMap("SET-COOKIE",Collections.singletonList(bad)));
                throw new AssertionError("Accepted invalid session");
            } catch (IOException expected) {}
        }
        for (int status : new int[]{0,200,201,204,301,400,403,429,502,503})
            if ((status==204)!=(BugReport.error(status)==null)) throw new AssertionError(status);
        System.out.println("Report session and delivery checks passed");
    }
}
