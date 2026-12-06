package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * KIỂM THỬ KHỐI 3 - THỰC ĐƠN, BÀN, SIZE / TOPPING (TV2): CRUD dùng chung, kiểm tra dữ liệu, giá tùy chọn do máy chủ tính.
 */
class MenuTableApiTest extends ApiTestBase {

    @Test
    void menuAndShopInfo() throws Exception {
        // Thông tin quán mở tự do (màn đăng nhập cần tên quán); thực đơn phải đăng nhập
        mvc.perform(get("/api/shop")).andExpect(status().isOk()).andExpect(jsonPath("$.aiMode").value("OFFLINE"))
                .andExpect(jsonPath("$.firebaseEnabled").value(false));
        mvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
        String staff = login("nhanvien", "nhanvien123");
        mvc.perform(auth(get("/api/categories"), staff)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(4));
        mvc.perform(auth(get("/api/products"), staff).param("categoryId", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].categoryName").value("Cà phê"))
                .andExpect(jsonPath("$[0].bestSeller").isBoolean());
    }

    @Test
    void validationAndCrudRules() throws Exception {
        String staff = login("nhanvien", "nhanvien123");
        read(auth(post("/api/orders"), staff).content("{\"orderType\":\"TAKEAWAY\",\"items\":[]}"), 400);   // chưa chọn món
        read(auth(post("/api/orders"), staff).content("{\"orderType\":\"DINE_IN\",\"items\":[{\"productId\":1,\"quantity\":1}]}"), 400);

        String manager = login("quanly", "quanly123");
        read(auth(delete("/api/categories/1"), manager), 409);   // danh mục còn món
        JsonNode t = read(auth(post("/api/tables"), manager).content("{\"name\":\"Bàn test\",\"seats\":2,\"active\":true}"), 201);
        read(auth(post("/api/tables"), manager).content("{\"name\":\"Bàn test\",\"seats\":2,\"active\":true}"), 409); // trùng tên
        long tid = t.path("id").asLong();
        JsonNode upd = read(auth(put("/api/tables/" + tid), manager).content("{\"name\":\"Bàn test 2\",\"seats\":6,\"active\":false}"), 200);
        assertThat(upd.path("seats").asInt()).isEqualTo(6);
        read(auth(delete("/api/tables/" + tid), manager), 204);
        read(auth(get("/api/tables/" + tid), manager), 404);
    }

    /** Id tùy chọn có tên name trong danh sách GET /api/product-options. */
    private static long optionId(JsonNode list, String name) {
        for (JsonNode o : list) {
            if (o.path("name").asText().equals(name)) {
                return o.path("id").asLong();
            }
        }
        throw new AssertionError("Không có tùy chọn " + name);
    }

    @Test
    void toppingsArePricedCheckedAndDeducted() throws Exception {
        String staff = login("nhanvien", "nhanvien123");
        String manager = login("quanly", "quanly123");
        // Tùy chọn mẫu của Trà & Trà sữa (danh mục 2): Size M / L (chọn 1) + Topping; không lẫn tùy chọn của Cà phê
        JsonNode tea = read(auth(get("/api/product-options"), staff).param("categoryId", "2"), 200);
        long sizeM = optionId(tea, "Size M");
        long sizeL = optionId(tea, "Size L");
        long pearl = optionId(tea, "Trân châu đường đen");
        assertThat(tea.toString()).doesNotContain("Thêm shot cà phê");
        long shot = optionId(read(auth(get("/api/product-options"), staff).param("categoryId", "1"), 200), "Thêm shot cà phê");

        // 2 Trà sữa trân châu (35.000) + Size L (8.000) + trân châu (8.000) = 51.000 / ly -> 102.000; giá do máy chủ tính
        double pearl0 = ingredient(staff, "Trân châu đường đen").path("stock").asDouble();
        String item = "{\"orderType\":\"TAKEAWAY\",\"items\":[{\"productId\":7,\"quantity\":2,\"optionIds\":[%s]}]}";
        JsonNode o = read(auth(post("/api/orders"), staff).content(item.formatted(pearl + "," + sizeL)), 201);
        JsonNode line = o.path("items").get(0);
        assertThat(line.path("optionsText").asText()).isEqualTo("Size L, Trân châu đường đen");
        assertThat(line.path("optionsPrice").asLong()).isEqualTo(16000);
        assertThat(line.path("unitPrice").asLong()).isEqualTo(35000);
        assertThat(line.path("lineTotal").asLong()).isEqualTo(102000);
        assertThat(o.path("totalAmount").asLong()).isEqualTo(102000);

        // Nhóm "chọn 1" mà chọn 2 size -> 400; tùy chọn của Cà phê gắn vào Trà sữa -> 400; tùy chọn không tồn tại -> 400
        read(auth(post("/api/orders"), staff).content(item.formatted(sizeM + "," + sizeL)), 400);
        read(auth(post("/api/orders"), staff).content(item.formatted(String.valueOf(shot))), 400);
        read(auth(post("/api/orders"), staff).content(item.formatted("999999")), 400);

        // Quầy bấm Xong: trừ trân châu của công thức (50 g x 2) VÀ của topping (30 g x 2)
        moveTo(staff, o.path("id").asLong(), "READY");
        assertThat(ingredient(staff, "Trân châu đường đen").path("stock").asDouble()).isEqualTo(pearl0 - 100 - 60);

        // Nhân viên không sửa được tùy chọn; quản lý tắt "Đang bán" -> app thấy soldOut, gọi món kèm topping đó -> 409
        JsonNode p = read(auth(get("/api/product-options/" + pearl), staff), 200);
        String body = """
                {"groupName":"Topping","name":"Trân châu đường đen","price":8000,"singleChoice":false,"categoryId":%d,
                 "ingredientId":%d,"ingredientQty":30,"available":%s,"sortOrder":1}""";
        read(auth(put("/api/product-options/" + pearl), staff)
                .content(body.formatted(p.path("categoryId").asLong(), p.path("ingredientId").asLong(), "false")), 403);
        JsonNode off = read(auth(put("/api/product-options/" + pearl), manager)
                .content(body.formatted(p.path("categoryId").asLong(), p.path("ingredientId").asLong(), "false")), 200);
        assertThat(off.path("soldOut").asBoolean()).isTrue();
        read(auth(post("/api/orders"), staff).content(item.formatted(String.valueOf(pearl))), 409);
        read(auth(put("/api/product-options/" + pearl), manager)
                .content(body.formatted(p.path("categoryId").asLong(), p.path("ingredientId").asLong(), "true")), 200);

        // Kho không đủ 1 phần -> tự hiện "hết" dù đang bán; thiếu lượng nguyên liệu -> 400; trùng tên trong nhóm -> 409
        long jelly = read(auth(post("/api/ingredients"), manager).content("{\"name\":\"Thạch thử\",\"unit\":\"g\",\"stock\":10,\"minStock\":0}"), 201)
                .path("id").asLong();
        String newOpt = "{\"groupName\":\"Topping\",\"name\":\"Thạch thử\",\"price\":5000,\"categoryId\":2,\"ingredientId\":" + jelly
                + "%s,\"available\":true}";
        read(auth(post("/api/product-options"), manager).content(newOpt.formatted("")), 400);
        JsonNode jellyOpt = read(auth(post("/api/product-options"), manager).content(newOpt.formatted(",\"ingredientQty\":30")), 201);
        assertThat(jellyOpt.path("soldOut").asBoolean()).isTrue();
        read(auth(post("/api/product-options"), manager).content(newOpt.formatted(",\"ingredientQty\":30")), 409);
        // Nguyên liệu đang được tùy chọn trừ kho -> không xóa được; tùy chọn chưa vào đơn nào thì xóa được
        read(auth(delete("/api/ingredients/" + jelly), manager), 409);
        read(auth(delete("/api/product-options/" + jellyOpt.path("id").asLong()), manager), 204);
        read(auth(delete("/api/ingredients/" + jelly), manager), 204);
        // Tùy chọn đã có trong đơn -> không xóa (giữ đúng bill cũ), chỉ tắt "Đang bán"
        read(auth(delete("/api/product-options/" + sizeL), manager), 409);

        // Trợ lý AI (chế độ cơ bản) trả lời về topping
        JsonNode chat = read(auth(post("/api/chat"), staff).content("{\"message\":\"Có topping gì?\"}"), 200);
        assertThat(chat.path("reply").asText()).contains("Trân châu đường đen").contains("Size L");
    }
}
