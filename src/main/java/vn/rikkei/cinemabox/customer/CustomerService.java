package vn.rikkei.cinemabox.customer;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.DuplicateException;
import vn.rikkei.cinemabox.common.PageResponse;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;

@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Transactional
    public CustomerResponse create(CreateCustomerRequest req) {
        if (customerRepository.existsByEmailIgnoreCase(req.email())) {
            throw new DuplicateException("Email đã tồn tại: " + req.email());
        }
        Customer c = new Customer();
        c.setFullName(req.fullName());
        c.setEmail(req.email());
        c.setPhone(req.phone());
        c.setMemberLevel(req.memberLevel() == null ? "STANDARD" : req.memberLevel());
        // saveAndFlush: nếu hai request cùng email chạy song song, ràng buộc UNIQUE sẽ báo lỗi ngay tại đây (-> 409)
        return CustomerResponse.from(customerRepository.saveAndFlush(c));
    }

    public CustomerResponse getById(Long id) {
        return customerRepository.findById(id)
                .map(CustomerResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + id));
    }

    /** memberLevel = null: lấy mọi khách. Tham số đã được controller kiểm tra phạm vi. */
    public PageResponse<CustomerResponse> list(int page, int size, String memberLevel) {
        long total = (memberLevel == null) ? customerRepository.count()
                : customerRepository.countByMemberLevel(memberLevel);
        int totalPages = (int) ((total + size - 1) / size);

        // Trang vượt quá số trang: trả content rỗng, không truy vấn (tránh tràn số ở offset).
        if ((long) page * size >= total) {
            return new PageResponse<>(List.of(), page, size, total, totalPages);
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").ascending());
        Page<Customer> data = (memberLevel == null)
                ? customerRepository.findAll(pageable)
                : customerRepository.findByMemberLevel(memberLevel, pageable);
        return PageResponse.from(data.map(CustomerResponse::from));
    }
}
