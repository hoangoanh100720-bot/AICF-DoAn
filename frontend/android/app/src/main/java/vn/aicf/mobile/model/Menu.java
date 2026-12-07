package vn.aicf.mobile.model;

public final class Menu {

    private Menu() {
    }

    public static class Category {
        public long id;
        public String name;
        public String description;
        public String icon;
        public int sortOrder;
    }

    public static class Product {
        public long id;
        public long categoryId;
        public String categoryName;
        public String name;
        public String description;
        public long price;
        public String imageUrl;
        public boolean available;
        public boolean bestSeller;
        public boolean soldOut;
        public String missingIngredients;

        public boolean canOrder() {
            return available && !soldOut;
        }
    }

    public static class Option {
        public long id;
        public String groupName;
        public String name;
        public long price;
        public boolean singleChoice;
        public Long categoryId;
        public String categoryName;
        public Long ingredientId;
        public String ingredientName;
        public String ingredientUnit;
        public Double ingredientQty;
        public boolean available;
        public boolean soldOut;
        public int sortOrder;
    }

    public static class Table {
        public long id;
        public String name;
        public String area;
        public int seats;
        public boolean active;
    }
}
