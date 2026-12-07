package vn.aicf.mobile.model;

import java.util.List;

public final class Account {

    private Account() {
    }

    public static class User {
        public long id;
        public String username;
        public String fullName;
        public String email;
        public String phone;
        public String role;
        public String roleLabel;
        public boolean active;
        public boolean hasPassword;
        public List<String> permissions;
    }

    public static class AuthResponse {
        public String token;
        public User user;
    }

    public static class Setup {
        public boolean needsOwner;
        public boolean mailReady;
    }

    public static class SentTo {
        public String sentTo;
    }

    public static class PasswordView {
        public String password;
    }

    public static class PermInfo {
        public String code;
        public String group;
        public String label;
    }

    public static class RolePerms {
        public String role;
        public String label;
        public boolean editable;
        public List<String> perms;
    }

    public static class PermMatrix {
        public List<PermInfo> perms;
        public List<RolePerms> roles;
    }
}
