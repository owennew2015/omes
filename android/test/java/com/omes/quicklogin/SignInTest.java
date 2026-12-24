package com.omes.quicklogin;

import static org.junit.Assert.*;
import com.omes.quicklogin.SignIn.Act;
import java.util.*;
import org.junit.Test;

public class SignInTest {
    static final String CAS = "https://cas.xmu.edu.my";
    final Set<String> trusted = new HashSet<String>();
    final SignIn s = new SignIn(new HostPolicy(trusted), 0, 30000);

    static Page form(String origin, boolean empty, boolean ready, boolean extra, String error) {
        return new Page(origin, true, empty, ready, extra, error);
    }
    static Page noForm(String origin) { return new Page(origin, false, false, false, false, ""); }

    @Test public void fillsThenPressesOnce() {
        assertEquals(Act.WAIT, s.next(0, null));
        assertEquals(Act.FILL, s.next(500, form(CAS, true, false, false, "")));
        s.filled(500);
        assertEquals(Act.PRESS, s.next(1000, form(CAS, false, true, false, "")));
        s.pressed(1000);
        for (int t = 1500; t < 8500; t += 500) assertEquals(Act.WAIT, s.next(t, form(CAS, false, true, false, "")));
        assertEquals(Act.NEEDS_PERSON, s.next(9500, form(CAS, false, true, false, "")));
    }
    @Test public void neverPressesAgainAfterAWrongPassword() {
        s.next(0, form(CAS, true, false, false, "")); s.filled(0); s.pressed(500);
        Page wrong = form(CAS, false, true, false, "Login failure Incorrect password");
        assertEquals(Act.REJECTED, s.next(1000, wrong));
        assertEquals(Act.REJECTED, s.next(60000, form(CAS, true, false, false, "")));
    }
    @Test public void typesAgainIfThePageClearedTheBoxesButGivesUpAfterThree() {
        for (int i = 0; i < 3; i++) {
            assertEquals(Act.FILL, s.next(i * 100, form(CAS, true, false, false, "")));
            s.filled(i * 100);
        }
        assertEquals(Act.NEEDS_PERSON, s.next(400, form(CAS, true, false, false, "")));
    }
    @Test public void leavesQuestionsAndCodesToThePerson() {
        s.next(0, form(CAS, true, false, false, "")); s.filled(0);
        assertEquals(Act.NEEDS_PERSON, s.next(500, form(CAS, false, true, true, "")));
        assertEquals(Act.NEEDS_PERSON, s.next(900, form(CAS, false, true, false, "")));
    }
    @Test public void leavesTheCodeBoxToThePersonEvenWhenItHidesTheLoginForm() {
        s.next(0, form(CAS, true, false, false, "")); s.filled(0);
        assertEquals(Act.NEEDS_PERSON, s.next(500, new Page(CAS, false, false, false, true, "")));
    }
    @Test public void asksBeforeUsingAnUnknownAddress() {
        Page portal = form("http://10.1.1.1", true, false, false, "");
        assertEquals(Act.ASK, s.next(0, portal));
        trusted.add("http://10.1.1.1");
        assertEquals(Act.FILL, s.next(500, portal));
    }
    @Test public void waitingForAnAnswerDoesNotTimeOut() {
        Page portal = form("http://10.1.1.1", true, false, false, "");
        assertEquals(Act.ASK, s.next(0, portal));
        assertEquals(Act.ASK, s.next(300000, portal));
    }
    @Test public void timesOutWhenNoLoginFormAppears() {
        assertEquals(Act.WAIT, s.next(29000, noForm(CAS)));
        assertEquals(Act.TIMEOUT, s.next(30001, noForm(CAS)));
    }
    @Test public void needsPersonWhenSomethingElseAppearsAfterPressing() {
        s.next(0, form(CAS, true, false, false, "")); s.filled(0); s.pressed(0);
        assertEquals(Act.WAIT, s.next(20000, noForm(CAS)));
        assertEquals(Act.NEEDS_PERSON, s.next(31000, noForm(CAS)));
    }
    @Test public void hostRules() {
        HostPolicy h = new HostPolicy(trusted);
        assertTrue(h.allowed("https://cas.xmu.edu.my"));
        assertTrue(h.allowed("https://acad.xmu.edu.my"));
        for (String bad : new String[] {"http://cas.xmu.edu.my", "https://cas.xmu.edu.my.evil.com", "https://evilcas.xmu.edu.my",
                "https://cas.xmu.edu.my:8443", "null", "", null}) assertFalse(String.valueOf(bad), h.allowed(bad));
    }
    @Test public void readsWhatThePageScriptReturns() {
        Page p = Page.parse("{\"origin\":\"https://cas.xmu.edu.my\",\"login\":true,\"empty\":false,\"ready\":true,\"extra\":false,\"error\":\"no\"}");
        assertTrue(p.login && p.ready && !p.empty && !p.extra);
        assertEquals("no", p.error);
        assertNull(Page.parse("null"));
        assertNull(Page.parse(null));
        assertNull(Page.parse("<junk"));
    }
}
