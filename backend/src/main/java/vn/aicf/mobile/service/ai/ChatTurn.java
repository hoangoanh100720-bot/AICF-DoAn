package vn.aicf.mobile.service.ai;

public record ChatTurn(String role, String content) {

    public boolean fromUser() {
        return "USER".equals(role);
    }
}
