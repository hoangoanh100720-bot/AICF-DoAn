package vn.aicf.mobile.domain;

public enum ItemStage {
    PENDING("Chờ pha"),
    READY("Xong · chờ mang ra"),
    SERVED("Đã mang ra");

    private final String label;

    ItemStage(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
