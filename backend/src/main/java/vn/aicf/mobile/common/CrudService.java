package vn.aicf.mobile.common;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

public abstract class CrudService<E extends BaseEntity, REQ, RES> {

    protected final JpaRepository<E, Long> repository;

    protected CrudService(JpaRepository<E, Long> repository) {
        this.repository = repository;
    }

    protected abstract String resourceName();

    protected abstract E newEntity();

    protected abstract void apply(REQ request, E entity);

    protected abstract RES toResponse(E entity);

    protected Sort defaultSort() {
        return Sort.by("id");
    }

    protected void validate(REQ request, E existing) {
    }

    protected void beforeDelete(E entity) {
    }

    @Transactional(readOnly = true)
    public List<RES> findAll() {
        return repository.findAll(defaultSort()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<RES> findAll(Map<String, String> filters) {
        return findAll();
    }

    @Transactional(readOnly = true)
    public RES findById(Long id) {
        return toResponse(getEntity(id));
    }

    @Transactional(readOnly = true)
    public E getEntity(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy " + resourceName() + " #" + id));
    }

    @Transactional
    public RES create(REQ request) {
        validate(request, null);
        E entity = newEntity();
        apply(request, entity);
        return toResponse(repository.save(entity));
    }

    @Transactional
    public RES update(Long id, REQ request) {
        E entity = getEntity(id);
        validate(request, entity);
        apply(request, entity);
        return toResponse(repository.save(entity));
    }

    @Transactional
    public void delete(Long id) {
        E entity = getEntity(id);
        beforeDelete(entity);
        repository.delete(entity);
    }
}
