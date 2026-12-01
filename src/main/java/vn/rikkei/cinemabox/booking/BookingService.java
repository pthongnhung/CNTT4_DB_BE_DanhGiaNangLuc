package vn.rikkei.cinemabox.booking;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.InvalidStateException;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@Service
public class BookingService {

    private static final String CONFIRMED = "CONFIRMED";
    private static final String CANCELLED = "CANCELLED";

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PaymentGateway paymentGateway;

    public BookingService(BookingRepository bookingRepository, CustomerRepository customerRepository,
                          ShowtimeRepository showtimeRepository, PaymentGateway paymentGateway) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.paymentGateway = paymentGateway;
    }

    /**
     * Đặt vé trong MỘT transaction:
     * 1) khoá dòng suất chiếu (SELECT ... FOR UPDATE) -> các request cùng suất xếp hàng tuần tự,
     *    nên "kiểm tra ghế -> thanh toán -> trừ ghế" không bị chen ngang;
     * 2) kiểm tra ghế TRƯỚC khi thanh toán (hết ghế thì 409 ngay, không gọi cổng thanh toán);
     * 3) thanh toán; nếu bị từ chối thì PaymentFailedException làm transaction rollback,
     *    chưa có ghế nào bị trừ, chưa có vé nào được lưu;
     * 4) trừ ghế và lưu vé CONFIRMED.
     * Vì chỉ request giữ khoá mới thay đổi ghế, request thanh toán lỗi không "giữ chỗ" của người khác,
     * nên không bao giờ từ chối nhầm 409 khi thực tế còn đủ ghế.
     */
    @Transactional
    public BookingResponse create(CreateBookingRequest req) {
        Customer customer = customerRepository.findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId()));
        Showtime showtime = showtimeRepository.findByIdForUpdate(req.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId()));

        int quantity = req.quantity();
        if (showtime.getAvailableSeats() < quantity) {
            throw new NotEnoughSeatsException("Suất chiếu id=" + showtime.getId() + " chỉ còn "
                    + showtime.getAvailableSeats() + " ghế, không đủ " + quantity);
        }

        long total = showtime.getPrice() * quantity;
        if ("GOLD".equals(customer.getMemberLevel())) {
            total = total * 95 / 100; // giảm 5%, số nguyên dương nên chia nguyên = làm tròn xuống
        }

        String paymentRef = paymentGateway.charge(customer.getId(), total); // ném PaymentFailedException nếu bị từ chối

        showtime.setAvailableSeats(showtime.getAvailableSeats() - quantity);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(quantity);
        booking.setTotalAmount(total);
        booking.setStatus(CONFIRMED);
        booking.setPaymentRef(paymentRef);
        return BookingResponse.from(bookingRepository.saveAndFlush(booking));
    }

    /** Huỷ vé CONFIRMED: đổi sang CANCELLED và trả ghế. Khoá vé trước, rồi khoá suất chiếu. */
    @Transactional
    public BookingResponse cancel(Long id) {
        Booking booking = bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));
        if (!CONFIRMED.equals(booking.getStatus())) {
            throw new InvalidStateException("Vé id=" + id + " đang ở trạng thái " + booking.getStatus()
                    + ", chỉ huỷ được vé CONFIRMED");
        }
        Showtime showtime = showtimeRepository.findByIdForUpdate(booking.getShowtime().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu của vé id=" + id));
        showtime.setAvailableSeats(showtime.getAvailableSeats() + booking.getQuantity());
        booking.setStatus(CANCELLED);
        return BookingResponse.from(bookingRepository.saveAndFlush(booking));
    }
}
