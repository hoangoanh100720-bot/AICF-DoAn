package vn.aicf.mobile.model;

import java.util.List;

public final class Hr {

    private Hr() {
    }

    public static class Today {
        public String state;
        public Attendance record;
        public Schedule schedule;
        public boolean canResume;
        public String resumeNote;
    }

    public static class Attendance {
        public long id;
        public String workDate;
        public String checkIn;
        public String checkOut;
        public int breakMinutes;
        public int lateMinutes;
        public int earlyMinutes;
        public Integer workedMinutes;
        public String shiftStart;
        public String shiftEnd;
        public int reopenCount;
    }

    public static class Schedule {
        public long id;
        public long userId;
        public String fullName;
        public String roleLabel;
        public String workDate;
        public String startTime;
        public String endTime;
        public String note;
    }

    public static class MonthReport {
        public String month;
        public List<MonthRow> rows;
        public List<Attendance> days;
    }

    public static class MonthRow {
        public long userId;
        public String fullName;
        public String roleLabel;
        public int days;
        public int workedMinutes;
        public int lateCount;
        public int lateMinutes;
        public int earlyCount;
        public long hourlyRate;
        public long salary;
        public long advances;
        public long netPay;
    }

    public static class Request {
        public long id;
        public long userId;
        public String fullName;
        public String type;
        public String fromDate;
        public String toDate;
        public Long amount;
        public String reason;
        public String status;
        public String statusLabel;
        public String decidedByName;
        public String decidedAt;
        public String decisionNote;
        public String createdAt;
    }

    public static class CopyResult {
        public int copied;
        public int skipped;
    }
}
