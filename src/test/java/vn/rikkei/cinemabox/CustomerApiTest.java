package vn.rikkei.cinemabox;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class CustomerApiTest {

    @Autowired
    private MockMvc mvc;

    private org.springframework.test.web.servlet.ResultActions postCustomer(String json) throws Exception {
        return mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void taoHopLe_201_macDinhStandard_docLaiDuoc() throws Exception {
        postCustomer("{\"fullName\":\"Trần Thị Thu\",\"email\":\"thu.tran@example.com\",\"phone\":\"0912345678\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        mvc.perform(get("/api/customers/9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("thu.tran@example.com"));
    }

    @Test
    void duLieuSai_400_detailsNeuTungTruong() throws Exception {
        postCustomer("{\"fullName\":\"   \",\"email\":\"khong-phai-email\",\"phone\":\"0412345678\","
                + "\"memberLevel\":\"VIP\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.length()").value(4))
                .andExpect(jsonPath("$.details[?(@.field=='fullName')]").exists())
                .andExpect(jsonPath("$.details[?(@.field=='email')]").exists())
                .andExpect(jsonPath("$.details[?(@.field=='phone')]").exists())
                .andExpect(jsonPath("$.details[?(@.field=='memberLevel')]").exists());
    }

    @Test
    void emailTrung_409() throws Exception {
        postCustomer("{\"fullName\":\"A\",\"email\":\"an.nguyen@example.com\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    void jsonHong_400_khongPhai500() throws Exception {
        postCustomer("{khong-hop-le").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void khongTonTai_404() throws Exception {
        mvc.perform(get("/api/customers/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void danhSach_macDinh_loc_trangVuotQua() throws Exception {
        mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(6))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(6))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get("/api/customers?memberLevel=GOLD"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(1));
        mvc.perform(get("/api/customers?page=5&size=6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(8));
        mvc.perform(get("/api/customers?page=2147483647&size=25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void thamSoSai_400() throws Exception {
        for (String q : new String[]{"page=-1", "size=0", "size=26", "page=abc", "size=xyz", "memberLevel=VIP"}) {
            mvc.perform(get("/api/customers?" + q))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        }
    }
}
