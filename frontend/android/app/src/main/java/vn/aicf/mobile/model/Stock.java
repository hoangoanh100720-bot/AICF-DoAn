package vn.aicf.mobile.model;

import java.util.List;

public final class Stock {

    private Stock() {
    }

    public static class Ingredient {
        public long id;
        public String name;
        public String unit;
        public double stock;
        public double minStock;
        public boolean low;
        public long usedIn;
    }

    public static class Movement {
        public String ingredientName;
        public String unit;
        public double change;
        public String reasonLabel;
        public double stockAfter;
        public String orderCode;
        public String note;
        public String byName;
        public String createdAt;
    }

    public static class Forecast {
        public int basedOnDays;
        public int outCount;
        public int lowCount;
        public List<ForecastItem> items;
    }

    public static class ForecastItem {
        public long ingredientId;
        public String name;
        public String unit;
        public double stock;
        public double usedLast7Days;
        public Double daysLeft;
        public double suggestImport;
        public String status;
        public String statusLabel;
    }

    public static class Recipe {
        public List<RecipeLine> lines;
    }

    public static class RecipeLine {
        public long ingredientId;
        public String ingredientName;
        public String unit;
        public double quantity;
    }
}
