package com.omes.quicklogin;

final class Account {
    final String id, name, studentId, password, otherPassword;

    Account(String id, String name, String studentId, String password, String otherPassword) {
        this.id = id;
        this.name = name;
        this.studentId = studentId;
        this.password = password;
        this.otherPassword = otherPassword;
    }

    /** The acad password, which is the Wi-Fi one unless a different one was saved. */
    String acadPassword() {
        return otherPassword.isEmpty() ? password : otherPassword;
    }
}
