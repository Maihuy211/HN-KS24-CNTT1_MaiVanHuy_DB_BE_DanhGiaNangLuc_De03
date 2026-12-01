package vn.rikkei.cinemabox.booking;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.InvalidStateException;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final PaymentGateway paymentGateway;
    private final EntityManager entityManager;

    public BookingService(
            BookingRepository bookingRepository,
            CustomerRepository customerRepository,
            PaymentGateway paymentGateway,
            EntityManager entityManager) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.paymentGateway = paymentGateway;
        this.entityManager = entityManager;
    }

    @Transactional
    public BookingResponse createBooking(CreateBookingRequest req) {
        Customer customer = customerRepository.findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId()));

        Showtime showtime = entityManager.find(Showtime.class, req.showtimeId(), LockModeType.PESSIMISTIC_WRITE);
        if (showtime == null) {
            throw new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId());
        }

        if (showtime.getAvailableSeats() < req.quantity()) {
            throw new NotEnoughSeatsException(
                    "Suất chiếu id=" + req.showtimeId() + " chỉ còn " + showtime.getAvailableSeats() + " ghế");
        }

        long rawTotal = showtime.getPrice() * req.quantity();
        long totalAmount = "GOLD".equalsIgnoreCase(customer.getMemberLevel())
                ? (rawTotal * 80L) / 100L
                : rawTotal;

        // Nếu PaymentGateway ném PaymentFailedException, transaction sẽ tự rollback
        String paymentRef = paymentGateway.charge(customer.getId(), totalAmount);

        showtime.setAvailableSeats(showtime.getAvailableSeats() - req.quantity());

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(req.quantity());
        booking.setTotalAmount(totalAmount);
        booking.setStatus("CONFIRMED");
        booking.setPaymentRef(paymentRef);

        Booking saved = bookingRepository.save(booking);
        return BookingResponse.from(saved);
    }

    @Transactional
    public BookingResponse cancelBooking(Long id) {
        Booking booking = entityManager.find(Booking.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (booking == null) {
            throw new ResourceNotFoundException("Không tìm thấy vé id=" + id);
        }
        if (!"CONFIRMED".equals(booking.getStatus())) {
            throw new InvalidStateException("Vé id=" + id + " không ở trạng thái CONFIRMED");
        }

        Showtime showtime = entityManager.find(
                Showtime.class, booking.getShowtime().getId(), LockModeType.PESSIMISTIC_WRITE);
        showtime.setAvailableSeats(showtime.getAvailableSeats() + booking.getQuantity());
        booking.setStatus("CANCELLED");

        return BookingResponse.from(booking);
    }
}
