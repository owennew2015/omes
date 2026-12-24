package com.omes.quicklogin;

import static org.junit.Assert.*;
import org.junit.Test;

public class AccountListTest {
    @Test public void keepsEverythingThroughSaveAndLoad() throws Exception {
        AccountList a = new AccountList();
        a.put(new Account("1", "Me", "ABC1", "p\"\\ä 密", ""));
        a.put(new Account("2", "Lab", "ABC2", "x", "other"));
        AccountList b = AccountList.fromJson(a.toJson());
        assertEquals(2, b.all().size());
        assertEquals("p\"\\ä 密", b.get("1").password);
        assertEquals("p\"\\ä 密", b.get("1").acadPassword());
        assertEquals("other", b.get("2").acadPassword());
        assertEquals("x", b.get("2").password);
    }
    @Test public void editingKeepsThePlaceInTheList() {
        AccountList a = new AccountList();
        a.put(new Account("1", "Me", "A", "p", "")); a.put(new Account("2", "Lab", "B", "p", ""));
        a.put(new Account("1", "Mine", "A", "p2", ""));
        assertEquals("Mine", a.all().get(0).name);
        assertEquals(2, a.all().size());
    }
    @Test public void deletes() {
        AccountList a = new AccountList();
        a.put(new Account("1", "Me", "A", "p", ""));
        a.remove("1");
        assertTrue(a.all().isEmpty());
        assertNull(a.get("1"));
    }
    @Test public void emptyTextIsAnEmptyList() throws Exception {
        assertTrue(AccountList.fromJson("").all().isEmpty());
    }
}
