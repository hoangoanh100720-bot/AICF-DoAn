package vn.aicf.mobile.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.common.CrudService;
import vn.aicf.mobile.config.AppProperties;
import vn.aicf.mobile.domain.Product;
import vn.aicf.mobile.repository.CategoryRepository;
import vn.aicf.mobile.repository.OrderItemRepository;
import vn.aicf.mobile.repository.ProductRepository;
import vn.aicf.mobile.web.dto.CatalogDtos.ProductRequest;
import vn.aicf.mobile.web.dto.CatalogDtos.ProductResponse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class ProductService extends CrudService<Product, ProductRequest, ProductResponse> {

    static final int BEST_SELLER_COUNT = 3;
    static final int BEST_SELLER_DAYS = 30;
    private static final long BEST_SELLER_CACHE_MS = 60_000;

    public static final String IMAGE_URL_PREFIX = "/uploads/mon/";
    private static final Map<String, String> IMAGE_TYPES = Map.of("image/jpeg", "jpg", "image/png", "png", "image/webp", "webp");

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final OrderItemRepository orderItems;
    private final InventoryService inventory;
    private final Path imageDir;

    private volatile Set<Long> bestSellers = Set.of();
    private volatile long bestSellersAt;

    public ProductService(ProductRepository products, CategoryRepository categories, OrderItemRepository orderItems,
                          InventoryService inventory, AppProperties props) {
        super(products);
        this.products = products;
        this.categories = categories;
        this.orderItems = orderItems;
        this.inventory = inventory;
        this.imageDir = Path.of(props.dataDir(), "uploads", "mon");
    }

    @Override
    protected String resourceName() {
        return "món";
    }

    @Override
    protected Product newEntity() {
        return new Product();
    }

    @Override
    protected Sort defaultSort() {
        return Sort.by("category.sortOrder", "name");
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> findAll() {
        return withStock(products.findAll(defaultSort()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> findAll(Map<String, String> filters) {
        Long categoryId = parseLong(filters.get("categoryId"));
        String q = filters.get("q");
        String keyword = q == null || q.isBlank() ? null : q.trim().toLowerCase(Locale.ROOT);
        boolean onlyAvailable = Boolean.parseBoolean(filters.get("available"));
        return withStock(products.search(categoryId, keyword, onlyAvailable));
    }

    @Override
    protected void apply(ProductRequest r, Product p) {
        p.setCategory(categories.findById(r.categoryId())
                .orElseThrow(() -> ApiException.badRequest("Danh mục #" + r.categoryId() + " không tồn tại")));
        p.setName(r.name().trim());
        p.setDescription(r.description());
        p.setPrice(r.price());
        p.setImageUrl(r.imageUrl() == null || r.imageUrl().isBlank() ? null : r.imageUrl().trim());
        p.setAvailable(r.available());
    }

    // Tên file mới mỗi lần tải (kèm thời điểm): trình duyệt / WebView không hiện lại ảnh cũ đã lưu đệm.
    @Transactional
    public ProductResponse uploadImage(Long id, MultipartFile file) {
        String ext = file.getContentType() == null ? null : IMAGE_TYPES.get(file.getContentType().toLowerCase(Locale.ROOT));
        if (file.isEmpty() || ext == null) {
            throw ApiException.badRequest("Chỉ nhận ảnh JPG, PNG hoặc WEBP");
        }
        Product p = getEntity(id);
        String name = "mon-" + id + "-" + System.currentTimeMillis() + "." + ext;
        try {
            Files.createDirectories(imageDir);
            file.transferTo(imageDir.resolve(name).toAbsolutePath());
        } catch (IOException e) {
            throw ApiException.unavailable("Không lưu được ảnh trên máy chủ, thử lại sau");
        }
        String old = p.getImageUrl();
        p.setImageUrl(IMAGE_URL_PREFIX + name);
        if (old != null && old.startsWith(IMAGE_URL_PREFIX)) {
            try {
                Files.deleteIfExists(imageDir.resolve(Path.of(old.substring(IMAGE_URL_PREFIX.length())).getFileName()));
            } catch (IOException e) {
                // ảnh cũ còn sót lại trên đĩa không ảnh hưởng gì
            }
        }
        return toResponse(products.save(p));
    }

    @Override
    protected ProductResponse toResponse(Product p) {
        return toResponse(p, inventory.missingIngredients(List.of(p.getId())).get(p.getId()));
    }

    private List<ProductResponse> withStock(List<Product> list) {
        Map<Long, List<String>> missing = inventory.missingIngredients(list.stream().map(Product::getId).toList());
        return list.stream().map(p -> toResponse(p, missing.get(p.getId()))).toList();
    }

    private ProductResponse toResponse(Product p, List<String> missing) {
        return new ProductResponse(p.getId(), p.getCategory().getId(), p.getCategory().getName(), p.getCategory().getIcon(),
                p.getName(), p.getDescription(), p.getPrice(), p.getImageUrl(), p.isAvailable(), bestSellerIds().contains(p.getId()),
                missing != null, missing == null ? null : String.join(", ", missing));
    }

    private Set<Long> bestSellerIds() {
        long now = System.currentTimeMillis();
        if (now - bestSellersAt > BEST_SELLER_CACHE_MS) {
            bestSellers = new HashSet<>(orderItems.bestSellerIds(LocalDateTime.now().minusDays(BEST_SELLER_DAYS),
                    PageRequest.of(0, BEST_SELLER_COUNT)));
            bestSellersAt = now;
        }
        return bestSellers;
    }

    private static Long parseLong(String s) {
        try {
            return s == null || s.isBlank() ? null : Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("categoryId phải là số");
        }
    }
}
