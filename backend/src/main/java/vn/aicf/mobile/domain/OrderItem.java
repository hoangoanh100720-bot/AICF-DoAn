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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(name = "unit_price", nullable = false)
    private long unitPrice;

    @Column(nullable = false)
    private int quantity;

    private String note;

    @Column(name = "made_at")
    private LocalDateTime madeAt;

    @Column(name = "served_at")
    private LocalDateTime servedAt;

    @Column(name = "request_id")
    private String requestId;

    @Column(name = "options_text")
    private String optionsText;

    @Column(name = "options_price", nullable = false)
    private long optionsPrice;

    @BatchSize(size = 50)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "order_item_options", joinColumns = @JoinColumn(name = "order_item_id"))
    @Column(name = "option_id", nullable = false)
    private Set<Long> optionIds = new LinkedHashSet<>();

    public long lineTotal() {
        return (unitPrice + optionsPrice) * quantity;
    }

    public String describe() {
        return quantity + " " + productName + (optionsText == null ? "" : " (" + optionsText + ")");
    }

    public ItemStage stage() {
        if (servedAt != null) {
            return ItemStage.SERVED;
        }
        return madeAt != null ? ItemStage.READY : ItemStage.PENDING;
    }

    public boolean isMade() {
        return madeAt != null;
    }
}
