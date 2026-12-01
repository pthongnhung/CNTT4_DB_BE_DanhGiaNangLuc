package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test API đặt vé. Mỗi test chạy trên một context (và CSDL H2) mới để dữ liệu không ảnh hưởng nhau.
 * Dữ liệu mẫu dùng: khách 1 = GOLD, khách 2 = STANDARD; suất 9: giá 80.000, 100 ghế;
 * suất 7: 8 ghế; suất 10: 0 ghế; suất 6: 20 ghế, giá 110.000; suất 14: giá 250.000, 40 ghế.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class BookingApiTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    private static String body(long customerId, long showtimeId, int quantity) {
        return "{\"customerId\":" + customerId + ",\"showtimeId\":" + showtimeId + ",\"quantity\":" + quantity + "}";
    }

    private int book(long customerId, long showtimeId, int quantity) throws Exception {
        return mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                .content(body(customerId, showtimeId, quantity))).andReturn().getResponse().getStatus();
    }

    private int seats(long showtimeId) {
        return jdbc.queryForObject("SELECT available_seats FROM showtimes WHERE id = ?", Integer.class, showtimeId);
    }

    private int confirmedTickets(long showtimeId) {
        return jdbc.queryForObject(
                "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED'",
                Integer.class, showtimeId);
    }

    // ---------- Luồng cơ bản ----------

    @Test
    void datVeHopLe_truGheVaTinhDungTien() throws Exception {
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body(2, 9, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty());
        assertEquals(98, seats(9));
    }

    @Test
    void khachGold_giam5PhanTram() throws Exception {
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body(1, 9, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(152000)); // 160000 * 95%
    }

    @Test
    void duLieuSai_400_vaKhongDoiDuLieu() throws Exception {
        for (int q : new int[]{0, 6, -1}) {
            mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body(2, 9, q)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.details[0].field").value("quantity"));
        }
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content("{khong-phai-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        assertEquals(100, seats(9));
    }

    @Test
    void khachHoacSuatKhongTonTai_404() throws Exception {
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body(9999, 9, 1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body(2, 9999, 1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        assertEquals(100, seats(9));
    }

    // ---------- Không đủ ghế ----------

    @Test
    void datDungBangSoGheConLai_roiHetGhe409() throws Exception {
        // suất 7 còn 8 ghế: đặt 5 + 3 = 8 thì được, lần tiếp theo phải 409
        assertEquals(201, book(2, 7, 5));
        assertEquals(201, book(2, 7, 3));
        assertEquals(0, seats(7));
        long truoc = jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Long.class);
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body(2, 7, 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));
        assertEquals(truoc, jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Long.class));
        assertEquals(0, seats(7));
    }

    @Test
    void datNhieuHonSoGheConLai_409_khongDoiDuLieu() throws Exception {
        assertEquals(201, book(2, 7, 5)); // còn 3
        assertEquals(409, book(2, 7, 4));
        assertEquals(3, seats(7));
        assertEquals(409, book(2, 10, 1)); // suất 10 hết sạch ghế
        assertEquals(0, seats(10));
    }

    // ---------- Thanh toán lỗi: hoàn tác ----------

    @Test
    void thanhToanBiTuChoi_402_vaDuLieuDuocHoanTac() throws Exception {
        long vePhatSinhTruoc = jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Long.class);
        // suất 14: 250.000 x 5 = 1.250.000 > hạn mức 1.000.000 -> cổng từ chối
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body(2, 14, 5)))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));
        assertEquals(40, seats(14), "ghế phải giữ nguyên");
        assertEquals(0, confirmedTickets(14), "không được còn vé CONFIRMED của lần đặt lỗi");
        assertEquals(vePhatSinhTruoc, jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Long.class),
                "không được phát sinh dòng bookings nào");
    }

    // ---------- Huỷ vé ----------

    @Test
    void huyVe_traGhe_roiHuyLai409_veKhongTonTai404() throws Exception {
        assertEquals(201, book(2, 9, 3));
        assertEquals(97, seats(9));
        Long bookingId = jdbc.queryForObject("SELECT MAX(id) FROM bookings", Long.class);

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.quantity").value(3));
        assertEquals(100, seats(9));

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
        assertEquals(100, seats(9), "huỷ lần hai không được trả ghế thêm");

        mvc.perform(post("/api/bookings/9999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    // ---------- CSDL tự chặn ghế âm ----------

    @Test
    void csdlTuChanGheAm() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE showtimes SET available_seats = -1 WHERE id = 9"));
        assertEquals(100, seats(9));
    }

    // ---------- Đồng thời ----------

    /** Chạy các request cùng lúc (cùng xuất phát nhờ latch), trả về danh sách mã HTTP. */
    private List<Integer> chayDongThoi(List<String> bodies) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(bodies.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (String b : bodies) {
            futures.add(pool.submit(() -> {
                start.await();
                return mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(b))
                        .andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> f : futures) {
            codes.add(f.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return codes;
    }

    private static long dem(List<Integer> codes, int code) {
        return codes.stream().filter(c -> c == code).count();
    }

    @Test
    void dongThoi_khongBanVuotGhe() throws Exception {
        // suất 6 còn 20 ghế; 30 request x 1 vé cùng lúc -> đúng 20 thành công, 10 bị 409
        List<String> bodies = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            bodies.add(body(2, 6, 1));
        }
        List<Integer> codes = chayDongThoi(bodies);

        assertEquals(20, dem(codes, 201));
        assertEquals(10, dem(codes, 409));
        assertEquals(0, seats(6));
        assertEquals(20, confirmedTickets(6) - 5 /* vé mẫu: khách 5 đặt 5 vé ở suất 6 */);
    }

    @Test
    void dongThoi_lanThanhToanLoi_duLieuVaMaTraVeDung() throws Exception {
        // suất 14 (40 ghế, 250.000/vé): 10 request quantity=5 bị cổng từ chối (402),
        // 20 request quantity=1 hợp lệ (201). Request lỗi không được làm request hợp lệ bị từ chối nhầm.
        List<String> bodies = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            bodies.add(body(2, 14, 5));
        }
        for (int i = 0; i < 20; i++) {
            bodies.add(body(2, 14, 1));
        }
        List<Integer> codes = chayDongThoi(bodies);

        assertEquals(10, dem(codes, 402));
        assertEquals(20, dem(codes, 201));
        assertEquals(0, dem(codes, 409), "còn đủ ghế thì không được từ chối 409");
        assertEquals(20, seats(14));
        assertEquals(20, confirmedTickets(14));
        // ghế ban đầu = ghế còn lại + vé CONFIRMED bán thêm
        assertEquals(40, seats(14) + confirmedTickets(14));
        assertEquals(0L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE status = 'CONFIRMED' AND payment_ref IS NULL", Long.class));
    }

    @Test
    void dongThoi_haiSuatChieu_khongSuatNaoBanVuot() throws Exception {
        // suất 7: 8 ghế, suất 6: 20 ghế. Mỗi suất gửi 25 request x 1 vé.
        List<String> bodies = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            bodies.add(body(2, 7, 1));
            bodies.add(body(2, 6, 1));
        }
        chayDongThoi(bodies);

        assertEquals(0, seats(7));
        assertEquals(0, seats(6));
        assertEquals(8, confirmedTickets(7) - 2 /* vé mẫu suất 7: 2 vé */);
        assertEquals(20, confirmedTickets(6) - 5);
    }
}
