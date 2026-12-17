package io.reflectoring.demo.booking;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobRepository;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.user.User;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class BookingService {

    private final BookingRepository bookings;
    private final JobRepository jobs;
    private final ProviderProfileRepository profiles;

    public BookingService(BookingRepository bookings, JobRepository jobs,
                          ProviderProfileRepository profiles) {
        this.bookings = bookings;
        this.jobs = jobs;
        this.profiles = profiles;
    }

    @Transactional
    public Booking create(User customer, BookingRequest request) {
        Job job = jobs.findById(request.jobId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));

        if (!job.getCustomer().getId().equals(customer.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only book for your own jobs");
        }
        if (job.getStatus() != JobStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Job is not open");
        }

        ProviderProfile provider = profiles.findById(request.providerId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider not found"));

        if (provider.getTrade() != job.getTrade()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Provider's trade does not match the job");
        }
        if (bookings.existsByJobAndProviderAndStatusIn(job, provider,
                List.of(BookingStatus.PENDING, BookingStatus.ACCEPTED))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already sent a request to this provider for this job");
        }

        Booking booking = new Booking();
        booking.setJob(job);
        booking.setProvider(provider);
        booking.setMessage(request.message() == null ? null : request.message().trim());
        return bookings.save(booking);
    }

    @Transactional
    public Booking respond(User providerUser, Long bookingId, boolean accept) {
        ProviderProfile me = profiles.findByUser(providerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Create a provider profile first"));

        Booking booking = bookings.findById(bookingId)
                .filter(b -> b.getProvider().getId().equals(me.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Booking is already " + booking.getStatus());
        }

        if (accept) {
            Job job = booking.getJob();
            if (job.getStatus() != JobStatus.OPEN) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Job is no longer open");
            }
            job.setStatus(JobStatus.BOOKED);
            jobs.save(job);
            booking.setStatus(BookingStatus.ACCEPTED);
        } else {
            booking.setStatus(BookingStatus.DECLINED);
        }
        return bookings.save(booking);
    }

    public List<Booking> forCustomer(User customer) {
        return bookings.findByJobCustomerOrderByCreatedAtDesc(customer);
    }

    public List<Booking> forProvider(User providerUser) {
        return profiles.findByUser(providerUser)
                .map(bookings::findByProviderOrderByCreatedAtDesc)
                .orElse(List.of());
    }
}