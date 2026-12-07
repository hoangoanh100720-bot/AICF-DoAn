package vn.aicf.mobile.service;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.common.CrudService;
import vn.aicf.mobile.domain.Product;
import vn.aicf.mobile.domain.ProductOption;
import vn.aicf.mobile.repository.CategoryRepository;
import vn.aicf.mobile.repository.IngredientRepository;
import vn.aicf.mobile.repository.ProductOptionRepository;
import vn.aicf.mobile.web.dto.OptionDtos.OptionRequest;
import vn.aicf.mobile.web.dto.OptionDtos.OptionResponse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProductOptionService extends CrudService<ProductOption, OptionRequest, OptionResponse> {

    static final int MAX_PER_ITEM = 10;

    private final ProductOptionRepository options;
    private final CategoryRepository categories;
    private final IngredientRepository ingredients;

    public ProductOptionService(ProductOptionRepository options, CategoryRepository categories, IngredientRepository ingredients) {
        super(options);
        this.options = options;
        this.categories = categories;
        this.ingredients = ingredients;
    }

    public record Applied(String text, Set<Long> ids, long price) {
        public static final Applied NONE = new Applied(null, Set.of(), 0);
    }

    @Override
    protected String resourceName() {
        return "tùy chọn";
    }

    @Override
    protected ProductOption newEntity() {
        return new ProductOption();
    }

    @Override
    protected Sort defaultSort() {
        return Sort.by("groupName", "sortOrder", "id");
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionResponse> findAll(Map<String, String> filters) {
        String c = filters.get("categoryId");
        Long categoryId;
        try {
            categoryId = c == null || c.isBlank() ? null : Long.valueOf(c.trim());
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("categoryId phải là số");
        }
        return options.findAllWithRefs().stream()
                .filter(o -> categoryId == null || o.appliesTo(categoryId))
                .map(this::toResponse).toList();
    }

    @Override
    protected void validate(OptionRequest r, ProductOption existing) {
        if (options.existsSame(r.groupName().trim(), r.name().trim(), r.categoryId(), existing == null ? null : existing.getId())) {
            throw ApiException.conflict("Nhóm \"" + r.groupName().trim() + "\" đã có \"" + r.name().trim() + "\" cho cùng danh mục");
        }
        if (r.ingredientId() != null && r.ingredientQty() == null) {
            throw ApiException.badRequest("Nhập lượng nguyên liệu cho 1 phần (vd 30 g trân châu)");
        }
    }

    @Override
    protected void apply(OptionRequest r, ProductOption o) {
        o.setGroupName(r.groupName().trim());
        o.setName(r.name().trim());
        o.setPrice(r.price());
        o.setSingleChoice(r.singleChoice());
        o.setCategory(r.categoryId() == null ? null : categories.findById(r.categoryId())
                .orElseThrow(() -> ApiException.badRequest("Danh mục #" + r.categoryId() + " không tồn tại")));
        o.setIngredient(r.ingredientId() == null ? null : ingredients.findById(r.ingredientId())
                .orElseThrow(() -> ApiException.badRequest("Nguyên liệu #" + r.ingredientId() + " không tồn tại")));
        o.setIngredientQty(r.ingredientId() == null ? null : r.ingredientQty());
        o.setAvailable(r.available());
        o.setSortOrder(r.sortOrder());
    }

    @Override
    protected void beforeDelete(ProductOption o) {
        long used = options.countOrderUses(o.getId());
        if (used > 0) {
            throw ApiException.conflict("\"" + o.getName() + "\" đã có trong " + used + " món đã gọi, không xóa được để giữ đúng bill cũ."
                    + " Muốn ngừng bán thì tắt \"Đang bán\".");
        }
    }

    @Override
    protected OptionResponse toResponse(ProductOption o) {
        return new OptionResponse(o.getId(), o.getGroupName(), o.getName(), o.getPrice(), o.isSingleChoice(),
                o.getCategory() == null ? null : o.getCategory().getId(),
                o.getCategory() == null ? null : o.getCategory().getName(),
                o.getIngredient() == null ? null : o.getIngredient().getId(),
                o.getIngredient() == null ? null : o.getIngredient().getName(),
                o.getIngredient() == null ? null : o.getIngredient().getUnit(),
                o.getIngredientQty(), o.isAvailable(), o.isSoldOut(), o.getSortOrder());
    }

    public Applied resolve(Product p, List<Long> optionIds) {
        if (optionIds == null || optionIds.isEmpty()) {
            return Applied.NONE;
        }
        Set<Long> unique = new LinkedHashSet<>(optionIds);
        if (unique.size() > MAX_PER_ITEM) {
            throw ApiException.badRequest("Chọn tối đa " + MAX_PER_ITEM + " tùy chọn cho mỗi món");
        }
        Map<Long, ProductOption> byId = options.findWithRefs(unique).stream()
                .collect(Collectors.toMap(ProductOption::getId, Function.identity()));
        List<ProductOption> chosen = new ArrayList<>();
        Set<String> singleGroups = new HashSet<>();
        for (Long id : unique) {
            ProductOption o = byId.get(id);
            if (o == null || !o.appliesTo(p.getCategory().getId())) {
                throw ApiException.badRequest("Tùy chọn #" + id + " không áp dụng cho món \"" + p.getName() + "\", hãy làm mới thực đơn");
            }
            if (o.isSoldOut()) {
                throw ApiException.conflict("\"" + o.getName() + "\" đang hết, hãy chọn lại tùy chọn cho món \"" + p.getName() + "\"");
            }
            if (o.isSingleChoice() && !singleGroups.add(o.getGroupName().toLowerCase(Locale.ROOT))) {
                throw ApiException.badRequest("Nhóm \"" + o.getGroupName() + "\" chỉ được chọn 1 (món \"" + p.getName() + "\")");
            }
            chosen.add(o);
        }
        chosen.sort(Comparator.comparing(ProductOption::getGroupName).thenComparing(ProductOption::getSortOrder));
        return new Applied(chosen.stream().map(ProductOption::getName).collect(Collectors.joining(", ")),
                chosen.stream().map(ProductOption::getId).collect(Collectors.toCollection(LinkedHashSet::new)),
                chosen.stream().mapToLong(ProductOption::getPrice).sum());
    }
}
