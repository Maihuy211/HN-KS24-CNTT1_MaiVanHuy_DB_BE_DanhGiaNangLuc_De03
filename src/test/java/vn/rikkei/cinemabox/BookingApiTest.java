package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Test
    void datVeStandardThanhCong() throws Exception {
        int beforeSeats = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 9, "quantity": 2 }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty());

        int afterSeats = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();
        assertEquals(beforeSeats - 2, afterSeats);
    }

    @Test
    void datVeGoldGiam20PhanTram() throws Exception {
        // showtime 5: price=75000; quantity=3 -> raw=225000; GOLD 80% = 180000
        int beforeSeats = showtimeRepository.findById(5L).orElseThrow().getAvailableSeats();

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 1, "showtimeId": 5, "quantity": 3 }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(180000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        int afterSeats = showtimeRepository.findById(5L).orElseThrow().getAvailableSeats();
        assertEquals(beforeSeats - 3, afterSeats);
    }

    @Test
    void duLieuSaiTra400ValidationFailed() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 9, "quantity": 7 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("quantity"));
    }

    @Test
    void khongTimThayKhachHoacSuatChieuTra404() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 9999, "showtimeId": 9, "quantity": 1 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void khongDuGheTra409NotEnoughSeats() throws Exception {
        // showtime 10 has 0 available_seats
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 10, "quantity": 1 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

        assertEquals(0, showtimeRepository.findById(10L).orElseThrow().getAvailableSeats());
    }

    @Test
    void thanhToanBiTuChoiHoanTacDuLieu() throws Exception {
        // showtime 14: price=250000, quantity=5, customer 2 (STANDARD) -> 1,250,000 > 1,000,000
        int beforeSeats = showtimeRepository.findById(14L).orElseThrow().getAvailableSeats();
        long beforeBookings = bookingRepository.count();

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 14, "quantity": 5 }
                                """))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        int afterSeats = showtimeRepository.findById(14L).orElseThrow().getAvailableSeats();
        assertEquals(beforeSeats, afterSeats);
        assertEquals(beforeBookings, bookingRepository.count());
    }

    @Test
    void huyVeTraLaiGheVaHuyLanHaiTra409InvalidState() throws Exception {
        int beforeSeats = showtimeRepository.findById(3L).orElseThrow().getAvailableSeats();

        MvcResult createResult = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 3, "quantity": 2 }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String body = createResult.getResponse().getContentAsString();
        long bookingId = Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));

        assertEquals(beforeSeats - 2, showtimeRepository.findById(3L).orElseThrow().getAvailableSeats());

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(beforeSeats, showtimeRepository.findById(3L).orElseThrow().getAvailableSeats());

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
    }

    @Test
    void datVeDongThoiLanThanhToanLoi() throws Exception {
        // showtime 7: available_seats = 8, price = 90000
        // 10 valid requests (qty=1) + 4 failing-payment requests on showtime 14 (qty=5, price=250000 -> 1,250,000)
        int initialSeats7 = showtimeRepository.findById(7L).orElseThrow().getAvailableSeats();
        int initialSeats14 = showtimeRepository.findById(14L).orElseThrow().getAvailableSeats();
        long initialConfirmed7 = bookingRepository.findAll().stream()
                .filter(b -> b.getShowtime().getId().equals(7L) && "CONFIRMED".equals(b.getStatus()))
                .mapToInt(Booking::getQuantity)
                .sum();

        int totalThreads = 14;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();

        for (int i = 0; i < 10; i++) {
            tasks.add(() -> {
                ready.countDown();
                start.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        { "customerId": 2, "showtimeId": 7, "quantity": 1 }
                                        """))
                        .andReturn().getResponse().getStatus();
            });
        }
        for (int i = 0; i < 4; i++) {
            tasks.add(() -> {
                ready.countDown();
                start.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        { "customerId": 2, "showtimeId": 14, "quantity": 5 }
                                        """))
                        .andReturn().getResponse().getStatus();
            });
        }

        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> task : tasks) {
            futures.add(pool.submit(task));
        }
        ready.await();
        start.countDown();

        int count201 = 0;
        int count409 = 0;
        int count402 = 0;
        for (Future<Integer> f : futures) {
            int status = f.get();
            if (status == 201) count201++;
            else if (status == 409) count409++;
            else if (status == 402) count402++;
        }
        pool.shutdown();

        assertEquals(initialSeats7, count201);
        assertEquals(10 - initialSeats7, count409);
        assertEquals(4, count402);

        Showtime s7 = showtimeRepository.findById(7L).orElseThrow();
        Showtime s14 = showtimeRepository.findById(14L).orElseThrow();
        assertEquals(0, s7.getAvailableSeats());
        assertEquals(initialSeats14, s14.getAvailableSeats());

        long finalConfirmed7 = bookingRepository.findAll().stream()
                .filter(b -> b.getShowtime().getId().equals(7L) && "CONFIRMED".equals(b.getStatus()))
                .mapToInt(Booking::getQuantity)
                .sum();
        assertEquals(initialConfirmed7 + initialSeats7, finalConfirmed7);

        boolean allConfirmedHaveRef = bookingRepository.findAll().stream()
                .filter(b -> "CONFIRMED".equals(b.getStatus()))
                .allMatch(b -> b.getPaymentRef() != null && !b.getPaymentRef().isBlank());
        assertTrue(allConfirmedHaveRef);
        assertNotNull(s7.getAvailableSeats());
    }
}
