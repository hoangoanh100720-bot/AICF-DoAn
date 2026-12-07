package vn.aicf.mobile.model;

import java.util.List;

public final class Cash {

    private Cash() {
    }

    public static class Shift {
        public long id;
        public String status;
        public String openedByName;
        public String openedAt;
        public long openingCash;
        public long cashSales;
        public long cashIn;
        public long cashOut;
        public long expectedCash;
        public String closedByName;
        public String closedAt;
        public Long countedCash;
        public Long difference;
        public String note;
        public List<Entry> entries;
    }

    public static class Entry {
        public String type;
        public String typeLabel;
        public long amount;
        public String reason;
        public String createdByName;
        public String createdAt;
    }
}
