package vn.aicf.mobile.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Bảng ORDER_ITEMS - một dòng món trong đơn.
 * Không kế thừa BaseEntity vì bảng này không có cột created_at / updated_at (đi theo đơn cha).
 * Cột made_at / served_at / request_id thêm ở bước nâng cấp db/migration/V2__trang_thai_tung_mon.sql.
 */
@Getter
@Setter
@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private CustomerOrder order;

    /** Món gốc; có thể null nếu món đã bị xóa khỏi thực đơn sau này. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    /** Tên món TẠI THỜI ĐIỂM ĐẶT (snapshot). */
    @Column(name = "product_name", nullable = false)
    private String productName;

    /** Đơn giá TẠI THỜI ĐIỂM ĐẶT (snapshot). */
    @Column(name = "unit_price", nullable = false)
    private long unitPrice;

    @Column(nullable = false)
    private int quantity;

    /** Ghi chú riêng của món: "ít đá", "không đường"... */
    private String note;

    /** Lúc quầy bấm "Xong" cho món này; null = chưa pha xong. */
    @Column(name = "made_at")
    private LocalDateTime madeAt;

    /** Lúc bấm "Đã mang ra" cho món này; null = chưa mang ra. */
    @Column(name = "served_at")
    private LocalDateTime servedAt;

    /** Mã chống gửi trùng của lần gọi món đã thêm dòng này (xem OrderService.addItems). */
    @Column(name = "request_id")
    private String requestId;

    /** Tùy chọn đã chọn, CHỤP LẠI lúc gọi (thêm ở V3): "Size L, Trân châu đường đen"; null = không có. */
    @Column(name = "options_text")
    private String optionsText;

    /** Tổng giá tùy chọn của 1 phần (thêm ở V3). Thành tiền = (unitPrice + optionsPrice) x quantity. */
    @Column(name = "options_price", nullable = false)
    private long optionsPrice;

    /**
     * Mã các tùy chọn đã chọn - bảng order_item_options (thêm ở V3), để trừ kho nguyên liệu của topping khi pha xong.
     * {@code @ElementCollection}: danh sách giá trị đơn giản (không phải entity), lưu ở bảng phụ theo order_item_id.
     * {@code @BatchSize}: tải danh sách bill thì lấy tùy chọn của tối đa 50 món trong 1 câu truy vấn (không 1 câu / món).
     */
    @BatchSize(size = 50)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "order_item_options", joinColumns = @JoinColumn(name = "order_item_id"))
    @Column(name = "option_id", nullable = false)
    private Set<Long> optionIds = new LinkedHashSet<>();

    /** Thành tiền của dòng = (giá món + giá tùy chọn) x số lượng. */
    public long lineTotal() {
        return (unitPrice + optionsPrice) * quantity;
    }

    /** "2 Trà sữa trân châu (Size L, Kem tươi)" - dùng trong thông báo, lịch sử kho. */
    public String describe() {
        return quantity + " " + productName + (optionsText == null ? "" : " (" + optionsText + ")");
    }

    /**
     * Món đang ở đâu - mỗi món có trạng thái riêng, không phụ thuộc cả bill:
     * khách gọi thêm thì món mới ở PENDING, các ly đã mang ra vẫn là SERVED.
     */
    public ItemStage stage() {
        if (servedAt != null) {
            return ItemStage.SERVED;
        }
        return madeAt != null ? ItemStage.READY : ItemStage.PENDING;
    }

    /** Đã pha xong (kho đã trừ): không bớt được nữa, nhân viên không hủy bill được nữa. */
    public boolean isMade() {
        return madeAt != null;
    }
}
