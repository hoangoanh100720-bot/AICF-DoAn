package vn.aicf.mobile;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * KIỂM THỬ KHỐI 6 - KHO & CÔNG THỨC (TV5): trừ kho khi pha xong, nhập hàng, kiểm kho, cảnh báo sắp hết, gợi ý nhập.
 */
class InventoryApiTest extends ApiTestBase {

    @Test
    void inventoryDeductsByRecipeWhenReady() throws Exception {
        String manager = login("quanly", "quanly123");
        String staff = login("nhanvien", "nhanvien123");
        // Dữ liệu mẫu: 16 nguyên liệu; 1 ly Cà phê sữa đá (món #1) = 25 g cà phê bột + 30 ml sữa đặc
        assertThat(read(auth(get("/api/ingredients"), staff), 200).size()).isEqualTo(16);
        JsonNode recipe = read(auth(get("/api/products/1/recipe"), staff), 200);
        assertThat(recipe.path("lines").size()).isEqualTo(2);
        double coffee0 = ingredient(staff, "Cà phê bột").path("stock").asDouble();

        // Gọi 2 ly: chưa pha thì chưa trừ; bấm Xong (READY) -> trừ 2 x 25 g
        long id = takeaway(staff, 1, 2);
        assertThat(ingredient(staff, "Cà phê bột").path("stock").asDouble()).isEqualTo(coffee0);
        moveTo(staff, id, "PREPARING");
        moveTo(staff, id, "READY");
        assertThat(ingredient(staff, "Cà phê bột").path("stock").asDouble()).isEqualTo(coffee0 - 50);
        // Gọi thêm 1 ly -> pha xong lần nữa chỉ trừ món MỚI (không trừ lại 2 ly cũ)
        read(auth(post("/api/orders/" + id + "/items"), staff).content("{\"items\":[{\"productId\":1,\"quantity\":1}]}"), 200);
        moveTo(staff, id, "READY");
        assertThat(ingredient(staff, "Cà phê bột").path("stock").asDouble()).isEqualTo(coffee0 - 75);
        JsonNode hist = read(auth(get("/api/ingredients/movements"), staff), 200);
        assertThat(hist.get(0).path("reason").asText()).isEqualTo("SALE");
        assertThat(hist.get(0).path("orderCode").asText()).startsWith("DH");

        // Nhập hàng / kiểm kho: quản lý được, nhân viên không
        long coffeeId = ingredient(staff, "Cà phê bột").path("id").asLong();
        read(auth(post("/api/ingredients/" + coffeeId + "/import"), staff).content("{\"quantity\":100}"), 403);
        JsonNode imported = read(auth(post("/api/ingredients/" + coffeeId + "/import"), manager).content("{\"quantity\":1000,\"note\":\"Nhập đại lý\"}"), 200);
        assertThat(imported.path("stock").asDouble()).isEqualTo(coffee0 - 75 + 1000);
        JsonNode counted = read(auth(post("/api/ingredients/" + coffeeId + "/adjust"), manager).content("{\"actualStock\":2500}"), 200);
        assertThat(counted.path("stock").asDouble()).isEqualTo(2500);
        // Sửa nguyên liệu (PUT) không đổi tồn kho; xóa nguyên liệu còn trong công thức -> 409
        read(auth(put("/api/ingredients/" + coffeeId), manager).content("{\"name\":\"Cà phê bột\",\"unit\":\"g\",\"stock\":1,\"minStock\":800}"), 200);
        assertThat(ingredient(staff, "Cà phê bột").path("stock").asDouble()).isEqualTo(2500);
        read(auth(delete("/api/ingredients/" + coffeeId), manager), 409);
        // Nguyên liệu đã có lịch sử kho (đã nhập hàng) -> không xóa được, lịch sử còn nguyên; chưa có lịch sử thì xóa được
        long used = read(auth(post("/api/ingredients"), manager).content("{\"name\":\"Bột thử\",\"unit\":\"g\",\"minStock\":0}"), 201)
                .path("id").asLong();
        read(auth(post("/api/ingredients/" + used + "/import"), manager).content("{\"quantity\":100}"), 200);
        read(auth(delete("/api/ingredients/" + used), manager), 409);
        assertThat(read(auth(get("/api/ingredients/movements"), manager).param("ingredientId", String.valueOf(used)), 200).size()).isEqualTo(1);
        long unused = read(auth(post("/api/ingredients"), manager).content("{\"name\":\"Bột thử 2\",\"unit\":\"g\",\"minStock\":0}"), 201)
                .path("id").asLong();
        read(auth(delete("/api/ingredients/" + unused), manager), 204);

        // Xuống dưới ngưỡng -> quản lý nhận thông báo "Nguyên liệu sắp hết"
        JsonNode milk = ingredient(staff, "Sữa đặc");
        read(auth(put("/api/ingredients/" + milk.path("id").asLong()), manager).content(
                "{\"name\":\"Sữa đặc\",\"unit\":\"ml\",\"minStock\":" + (milk.path("stock").asDouble() - 10) + "}"), 200);
        long id2 = takeaway(staff, 1, 1);
        moveTo(staff, id2, "READY");
        assertThat(ingredient(staff, "Sữa đặc").path("low").asBoolean()).isTrue();
        boolean warned = false;
        for (JsonNode n : read(auth(get("/api/notifications"), manager), 200)) {
            warned |= n.path("title").asText().equals("Nguyên liệu sắp hết") && n.path("body").asText().contains("Sữa đặc");
        }
        assertThat(warned).isTrue();

        // Gợi ý nhập hàng: Sữa đặc đã dùng trong 7 ngày, đang sắp hết, nên nhập > 0
        JsonNode milkForecast = null;
        for (JsonNode fi : read(auth(get("/api/ingredients/forecast"), manager), 200).path("items")) {
            if (fi.path("name").asText().equals("Sữa đặc")) {
                milkForecast = fi;
            }
        }
        assertThat(milkForecast).isNotNull();
        assertThat(milkForecast.path("usedLast7Days").asDouble()).isGreaterThanOrEqualTo(120);
        assertThat(milkForecast.path("status").asText()).isEqualTo("LOW");
        assertThat(milkForecast.path("suggestImport").asDouble()).isGreaterThan(0);
        // Trợ lý AI (chế độ cơ bản) trả lời bằng đúng số liệu kho
        JsonNode chat = read(auth(post("/api/chat"), staff).content("{\"message\":\"Nguyên liệu nào sắp hết?\"}"), 200);
        assertThat(chat.path("reply").asText()).contains("Sữa đặc").contains("nên nhập");
        // "không" (bỏ dấu = "khong") chứa chữ "kho" nhưng KHÔNG phải câu hỏi về kho
        JsonNode tablesReply = read(auth(post("/api/chat"), staff).content("{\"message\":\"Còn bàn trống không?\"}"), 200);
        assertThat(tablesReply.path("reply").asText()).contains("bàn").doesNotContain("nhập hàng");

        // Công thức: sửa được, trùng nguyên liệu -> 400, nhân viên không sửa được
        long sugar = ingredient(staff, "Đường").path("id").asLong();
        read(auth(put("/api/products/2/recipe"), manager).content(
                "{\"lines\":[{\"ingredientId\":" + coffeeId + ",\"quantity\":20},{\"ingredientId\":" + coffeeId + ",\"quantity\":5}]}"), 400);
        read(auth(put("/api/products/2/recipe"), staff).content("{\"lines\":[]}"), 403);
        JsonNode newRecipe = read(auth(put("/api/products/2/recipe"), manager).content(
                "{\"lines\":[{\"ingredientId\":" + coffeeId + ",\"quantity\":22},{\"ingredientId\":" + sugar + ",\"quantity\":10}]}"), 200);
        assertThat(newRecipe.path("lines").size()).isEqualTo(2);
    }
}
