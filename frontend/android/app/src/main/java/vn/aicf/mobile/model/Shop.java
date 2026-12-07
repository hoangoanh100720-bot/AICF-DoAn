package vn.aicf.mobile.model;

import java.util.List;

public final class Shop {

    private Shop() {
    }

    public static class Info {
        public String name;
        public String address;
        public String hours;
        public Boolean openNow;
        public boolean firebaseEnabled;
        public String aiMode;
    }

    public static class Bank {
        public String bankBin;
        public String bankName;
        public String accountNo;
        public String accountName;
        public boolean configured;
    }

    public static class SePay {
        public boolean apiTokenSet;
    }

    public static class Mail {
        public String gmail;
        public boolean ready;
    }

    public static class Ai {
        public String geminiModel;
        public boolean geminiKeySet;
    }

    public static class Notice {
        public long id;
        public String title;
        public String body;
        public Long orderId;
        public boolean read;
        public String createdAt;
    }

    public static class Unread {
        public long unread;
    }

    public static class ChatReply {
        public String reply;
        public String mode;
        public String notice;
        public List<String> suggestions;
    }

    public static class ChatMessage {
        public String role;
        public String content;
        public String mode;
    }

    public static class ChatStatus {
        public String mode;
        public String provider;
        public List<String> suggestions;
    }

    public static class Dashboard {
        public String date;
        public long revenue;
        public long cashRevenue;
        public long transferRevenue;
        public long paidCount;
        public long orderCount;
        public long completedCount;
        public long cancelledCount;
        public List<TopProduct> topProducts;
        public List<DayRevenue> last7Days;
    }

    public static class TopProduct {
        public String productName;
        public long quantity;
        public long revenue;
    }

    public static class DayRevenue {
        public String date;
        public long revenue;
    }

    public static class Operations {
        public Cash.Shift currentShift;
        public int closedShifts;
        public Long cashDifference;
        public int scheduled;
        public int checkedIn;
        public int working;
        public int onBreak;
        public int late;
        public long pendingRequests;
    }
}
