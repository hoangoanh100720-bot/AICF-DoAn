package vn.aicf.mobile.ui.menu;

import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.bumptech.glide.Glide;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.model.Menu;
import vn.aicf.mobile.model.Stock;
import vn.aicf.mobile.ui.common.BaseActivity;
import vn.aicf.mobile.ui.common.FormDialog;
import vn.aicf.mobile.ui.common.Fmt;
import vn.aicf.mobile.ui.common.RowAdapter;
import vn.aicf.mobile.ui.common.Ui;

// Thực đơn & bàn: 4 thẻ Món / Topping / Danh mục / Bàn, mỗi thẻ thêm - sửa - xóa.
public class ManageActivity extends BaseActivity {

    private static final String[] TABS = {"Món", "Topping", "Danh mục", "Bàn"};

    private int tab;
    private Uri pickedImage;
    private boolean removeImage;
    private ImageView preview;

    private final ActivityResultLauncher<String> pickImage = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null && preview != null) {
                    pickedImage = uri;
                    removeImage = false;
                    preview.setImageURI(uri);
                }
            });

    private final RowAdapter<Menu.Product> products = new RowAdapter<>((row, p) -> row
            .image(p.imageUrl)
            .title(p.name)
            .sub(p.categoryName + " · " + Fmt.money(p.price))
            .pill(!p.available ? "Tạm ngưng bán" : p.soldOut ? "Đã hết · thiếu " + p.missingIngredients : p.bestSeller ? "Bán chạy" : null,
                    !p.available ? "warn" : p.soldOut ? "bad" : "info")
            .click(() -> editProduct(p)));

    private final RowAdapter<Menu.Option> options = new RowAdapter<>((row, o) -> row
            .title(o.name)
            .sub(o.groupName + (o.singleChoice ? " (chọn 1)" : "") + " · +" + Fmt.money(o.price) + " · "
                    + (o.categoryName != null ? o.categoryName : "Mọi món")
                    + (o.ingredientName != null ? " · trừ " + Fmt.qty(o.ingredientQty) + " " + o.ingredientUnit + " " + o.ingredientName : ""))
            .pill(!o.available ? "Ngừng bán" : o.soldOut ? "Hết nguyên liệu" : null, !o.available ? "warn" : "bad")
            .click(() -> editOption(o)));

    private final RowAdapter<Menu.Category> categories = new RowAdapter<>((row, c) -> row
            .title((c.icon == null ? "" : c.icon + " ") + c.name)
            .sub(c.description)
            .click(() -> editCategory(c)));

    private final RowAdapter<Menu.Table> tables = new RowAdapter<>((row, t) -> row
            .title(t.name)
            .sub((t.area == null ? "Chưa đặt khu vực" : t.area) + " · " + t.seats + " chỗ")
            .pill(t.active ? null : "Tạm ngưng", "warn")
            .click(() -> editTable(t)));

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        useList("Thực đơn & bàn");
        setTabs(TABS, i -> {
            tab = i;
            load();
        });
        showFab("Thêm", () -> {
            switch (tab) {
                case 0: editProduct(null); break;
                case 1: editOption(null); break;
                case 2: editCategory(null); break;
                default: editTable(null);
            }
        });
    }

    @Override
    protected void load() {
        fab.setText("Thêm " + TABS[tab].toLowerCase());
        switch (tab) {
            case 0: call(ApiClient.menu().products(), l -> show(products, l)); break;
            case 1: call(ApiClient.menu().options(), l -> show(options, l)); break;
            case 2: call(ApiClient.menu().categories(), l -> show(categories, l)); break;
            default: call(ApiClient.menu().tables(), l -> show(tables, l));
        }
    }

    private <T> void show(RowAdapter<T> adapter, List<T> items) {
        list.setAdapter(adapter);
        adapter.show(items);
        showEmpty(items.isEmpty(), "Chưa có " + TABS[tab].toLowerCase() + " nào");
    }

    private void editProduct(Menu.Product p) {
        call(ApiClient.menu().categories(), cats -> {
            String[] ids = new String[cats.size()];
            String[] labels = new String[cats.size()];
            for (int i = 0; i < cats.size(); i++) {
                ids[i] = String.valueOf(cats.get(i).id);
                labels[i] = (cats.get(i).icon == null ? "" : cats.get(i).icon + " ") + cats.get(i).name;
            }
            pickedImage = null;
            removeImage = false;
            preview = new ImageView(this);
            preview.setAdjustViewBounds(true);
            preview.setMaxHeight(Ui.dp(this, 160));
            if (p != null && p.imageUrl != null) {
                Glide.with(this).load(Fmt.mediaUrl(p.imageUrl)).into(preview);
            }
            LinearLayout imageBox = Ui.column(this, Ui.note(this, "Ảnh món"), preview, Ui.row(this,
                    Ui.outline(this, "Chọn ảnh từ máy", v -> pickImage.launch("image/*")),
                    Ui.outline(this, "Bỏ ảnh", v -> {
                        pickedImage = null;
                        removeImage = true;
                        preview.setImageDrawable(null);
                    })));

            FormDialog form = new FormDialog(this, p == null ? "Thêm món" : "Sửa món")
                    .text("name", "Tên món", p == null ? null : p.name).required()
                    .select("categoryId", "Danh mục", ids, labels, p == null ? null : String.valueOf(p.categoryId))
                    .number("price", "Giá (đồng)", p == null ? null : p.price).required()
                    .multiline("description", "Mô tả", p == null ? null : p.description)
                    .hint("Trợ lý AI dùng mô tả này để tư vấn món cho khách")
                    .extra(imageBox)
                    .toggle("available", "Đang bán", p == null || p.available)
                    .hint("Tắt để ngừng bán tạm thời. Kho hết nguyên liệu theo công thức thì món tự hiện \"Đã hết\"");
            if (p != null) {
                form.extra(deleteButton(form, "món " + p.name, () -> ApiClient.menu().deleteProduct(p.id)));
            }
            form.show(p == null ? "Thêm món" : "Lưu", f -> {
                Map<String, Object> body = ApiClient.body("name", f.text("name"), "categoryId", Long.valueOf(f.text("categoryId")),
                        "price", f.num("price"), "description", f.text("description"),
                        "imageUrl", removeImage || p == null ? null : p.imageUrl, "available", f.bool("available"));
                return p == null ? ApiClient.menu().createProduct(body) : ApiClient.menu().updateProduct(p.id, body);
            }, saved -> {
                if (pickedImage != null) {
                    upload(saved.id, pickedImage);
                } else {
                    toast("Đã lưu món " + saved.name);
                    load();
                }
            });
        });
    }

    private void upload(long productId, Uri uri) {
        byte[] jpeg;
        try {
            jpeg = shrink(uri);
        } catch (IOException e) {
            toast("Không đọc được ảnh này, hãy chọn ảnh khác");
            load();
            return;
        }
        MultipartBody.Part file = MultipartBody.Part.createFormData("file", "mon-" + productId + ".jpg",
                RequestBody.create(MediaType.parse("image/jpeg"), jpeg));
        call(ApiClient.menu().uploadImage(productId, file), p -> {
            toast("Đã lưu món và ảnh mới");
            load();
        }, (message, status) -> {
            toast("Đã lưu món nhưng chưa tải được ảnh: " + message);
            load();
        });
    }

    // Ảnh điện thoại 3-10 MB: thu về cạnh dài 1024px, JPEG khoảng 150 KB trước khi tải lên.
    // ImageDecoder tự xoay ảnh theo hướng chụp (EXIF).
    private byte[] shrink(Uri uri) throws IOException {
        Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri), (decoder, info, src) -> {
            int w = info.getSize().getWidth();
            int h = info.getSize().getHeight();
            float k = Math.min(1f, 1024f / Math.max(w, h));
            decoder.setTargetSize(Math.round(w * k), Math.round(h * k));
        });
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out);
        return out.toByteArray();
    }

    private void editOption(Menu.Option o) {
        call(ApiClient.menu().categories(), cats -> call(ApiClient.stock().ingredients(), ings -> {
            String[] catIds = new String[cats.size() + 1];
            String[] catLabels = new String[cats.size() + 1];
            catIds[0] = "";
            catLabels[0] = "Mọi món";
            for (int i = 0; i < cats.size(); i++) {
                catIds[i + 1] = String.valueOf(cats.get(i).id);
                catLabels[i + 1] = cats.get(i).name;
            }
            String[] ingIds = new String[ings.size() + 1];
            String[] ingLabels = new String[ings.size() + 1];
            ingIds[0] = "";
            ingLabels[0] = "Không trừ kho";
            for (int i = 0; i < ings.size(); i++) {
                Stock.Ingredient ing = ings.get(i);
                ingIds[i + 1] = String.valueOf(ing.id);
                ingLabels[i + 1] = ing.name + " (" + ing.unit + ")";
            }
            FormDialog form = new FormDialog(this, o == null ? "Thêm tùy chọn" : "Sửa tùy chọn")
                    .text("groupName", "Nhóm (Size / Topping)", o == null ? null : o.groupName).required()
                    .hint("Các tùy chọn cùng tên nhóm hiện chung 1 khối khi gọi món")
                    .text("name", "Tên tùy chọn", o == null ? null : o.name).required()
                    .number("price", "Giá cộng thêm (đồng)", o == null ? 0L : o.price).required()
                    .toggle("singleChoice", "Nhóm chỉ chọn 1", o != null && o.singleChoice)
                    .hint("Bật cho Size (M / L): lựa chọn đầu tiên còn bán được chọn sẵn")
                    .select("categoryId", "Áp cho danh mục", catIds, catLabels, o == null || o.categoryId == null ? "" : String.valueOf(o.categoryId))
                    .select("ingredientId", "Trừ kho nguyên liệu", ingIds, ingLabels, o == null || o.ingredientId == null ? "" : String.valueOf(o.ingredientId))
                    .decimal("ingredientQty", "Lượng nguyên liệu cho 1 phần", o == null ? null : o.ingredientQty)
                    .hint("vd 30 (g trân châu). Kho còn ít hơn 1 phần thì tùy chọn hiện \"Hết\"")
                    .number("sortOrder", "Thứ tự trong nhóm (số nhỏ hiện trước)", o == null ? 0L : (long) o.sortOrder)
                    .toggle("available", "Đang bán", o == null || o.available);
            if (o != null) {
                form.extra(deleteButton(form, "tùy chọn " + o.name, () -> ApiClient.menu().deleteOption(o.id)));
            }
            form.show(o == null ? "Thêm" : "Lưu", f -> {
                Map<String, Object> body = ApiClient.body("groupName", f.text("groupName"), "name", f.text("name"),
                        "price", f.num("price"), "singleChoice", f.bool("singleChoice"),
                        "categoryId", f.num("categoryId"), "ingredientId", f.num("ingredientId"),
                        "ingredientQty", f.dec("ingredientQty"), "sortOrder", f.num("sortOrder") == null ? 0 : f.num("sortOrder"),
                        "available", f.bool("available"));
                return o == null ? ApiClient.menu().createOption(body) : ApiClient.menu().updateOption(o.id, body);
            }, saved -> {
                toast("Đã lưu tùy chọn " + saved.name);
                load();
            });
        }));
    }

    private void editCategory(Menu.Category c) {
        FormDialog form = new FormDialog(this, c == null ? "Thêm danh mục" : "Sửa danh mục")
                .text("name", "Tên danh mục", c == null ? null : c.name).required()
                .text("icon", "Biểu tượng (emoji) ☕", c == null ? null : c.icon)
                .text("description", "Mô tả", c == null ? null : c.description)
                .number("sortOrder", "Thứ tự hiển thị (số nhỏ hiện trước)", c == null ? 0L : (long) c.sortOrder);
        if (c != null) {
            form.extra(deleteButton(form, "danh mục " + c.name, () -> ApiClient.menu().deleteCategory(c.id)));
        }
        form.show(c == null ? "Thêm" : "Lưu", f -> {
            Map<String, Object> body = ApiClient.body("name", f.text("name"), "icon", f.text("icon"),
                    "description", f.text("description"), "sortOrder", f.num("sortOrder") == null ? 0 : f.num("sortOrder"));
            return c == null ? ApiClient.menu().createCategory(body) : ApiClient.menu().updateCategory(c.id, body);
        }, saved -> {
            toast("Đã lưu danh mục " + saved.name);
            load();
        });
    }

    private void editTable(Menu.Table t) {
        FormDialog form = new FormDialog(this, t == null ? "Thêm bàn" : "Sửa bàn")
                .text("name", "Tên bàn", t == null ? null : t.name).required()
                .text("area", "Khu vực (Trong nhà / Sân vườn)", t == null ? null : t.area)
                .hint("Sơ đồ bàn nhóm các bàn theo khu vực")
                .number("seats", "Số chỗ", t == null ? 4L : (long) t.seats).required()
                .toggle("active", "Đang sử dụng", t == null || t.active)
                .hint("Tắt để ẩn bàn khỏi sơ đồ (đang sửa, cất đi...)");
        if (t != null) {
            form.extra(deleteButton(form, "bàn " + t.name, () -> ApiClient.menu().deleteTable(t.id)));
        }
        form.show(t == null ? "Thêm bàn" : "Lưu", f -> {
            Map<String, Object> body = ApiClient.body("name", f.text("name"), "area", f.text("area"),
                    "seats", f.num("seats"), "active", f.bool("active"));
            return t == null ? ApiClient.menu().createTable(body) : ApiClient.menu().updateTable(t.id, body);
        }, saved -> {
            toast("Đã lưu " + saved.name);
            load();
        });
    }

    private android.view.View deleteButton(FormDialog form, String what, Supplier<Call<Void>> delete) {
        return Ui.outline(this, "Xóa " + what, v -> Ui.confirm(this, "Xóa", "Xóa " + what + "? Không thể hoàn tác.", "Xóa",
                () -> call(delete.get(), ok -> {
                    form.dismiss();
                    toast("Đã xóa " + what);
                    load();
                })));
    }
}
