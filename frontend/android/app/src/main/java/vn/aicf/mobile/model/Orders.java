package vn.aicf.mobile.model;

import java.util.List;

public final class Orders {

    private Orders() {
    }

    public static class Order {
        public long id;
        public String code;
        public String createdByName;
        public Long tableId;
        public String tableName;
        public String status;
        public String statusLabel;
        public long totalAmount;
        public int itemCount;
        public String paymentMethod;
        public boolean paid;
        public String paidAt;
        public Long changeAmount;
        public String note;
        public String cancelReason;
        public List<Item> items;
        public String createdAt;

        public boolean isOpen() {
            return !"COMPLETED".equals(status) && !"CANCELLED".equals(status);
        }

        public String place() {
            return tableName != null ? tableName : "Mang về " + code.substring(code.length() - 4);
        }
    }

    public static class Item {
        public long id;
        public String productName;
        public int quantity;
        public String optionsText;
        public long lineTotal;
        public String note;
        public String stage;
        public String stageLabel;
    }

    public static class VietQr {
        public long amount;
        public String bankBin;
        public String bankName;
        public String accountNo;
        public String accountName;
        public String content;
        public String payload;
    }

    public static class PayCheck {
        public boolean paid;
        public boolean autoConfirm;
        public String message;
        public Order order;
    }
}
