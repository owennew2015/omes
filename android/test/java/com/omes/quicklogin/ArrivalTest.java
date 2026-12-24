package com.omes.quicklogin;

import static org.junit.Assert.*;
import org.junit.Test;

/** On a phone, acad shows its own page for a moment before sending people to the login page. */
public class ArrivalTest {
    static final String ACAD = "https://acad.xmu.edu.my", CAS = "https://cas.xmu.edu.my";
    final Arrival a = new Arrival(ACAD);
    final Page acad = new Page(ACAD, false, false, false, false, ""), login = new Page(CAS, true, true, false, false, "");

    boolean stay(Page p, int looks) {
        boolean arrived = false;
        for (int i = 0; i < looks; i++) arrived = a.look(p, false);
        return arrived;
    }

    @Test public void acadBeforeTheLoginPageIsNotSignedIn() { assertFalse(stay(acad, 100)); }

    @Test public void acadAfterTheLoginPageIsSignedInOnceItStays() {
        stay(acad, 4); a.visited(CAS + "/lyuapServer/login"); stay(login, 3);
        assertFalse(stay(acad, 5));
        assertTrue(stay(acad, 1));
    }
    @Test public void beingSentBackToTheLoginPageStartsTheCountAgain() {
        a.visited(CAS + "/x"); stay(acad, 5); stay(login, 1);
        assertFalse(stay(acad, 5));
    }
    @Test public void stillLoadingOrUnknownDoesNotCount() {
        a.visited(CAS + "/x");
        for (int i = 0; i < 20; i++) assertFalse(a.look(acad, true));
        assertFalse(stay(null, 20));
    }
    @Test public void aLoginFormOnAcadItselfIsNotSignedIn() {
        a.visited(CAS + "/x");
        assertFalse(stay(new Page(ACAD, true, true, false, false, ""), 20));
    }
    @Test public void acadPagesThemselvesAreNotTheLoginPage() {
        a.visited(ACAD + "/mobile/"); a.visited("about:blank"); a.visited(null);
        assertFalse(stay(acad, 20));
    }
}
