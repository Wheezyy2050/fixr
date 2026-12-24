package io.reflectoring.demo.job;

import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.user.User;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "jobs")
public class Job {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "customer_id")
    private User customer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Trade trade;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(nullable = false)
    private String area;

    /* Private until a provider accepts the job. */
    @Column(length = 200)
    private String streetAddress;

    /* Coarse point (about 1 km), used only for distance. */
    private Double latitude;
    private Double longitude;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private JobStatus status = JobStatus.OPEN;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /* Legacy filename collection. V2 renamed its table; JobPhoto is the new model. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "job_photos_legacy", joinColumns = @JoinColumn(name = "job_id"))
    @Column(name = "filename", nullable = false)
    private List<String> photos = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "job_status_history", joinColumns = @JoinColumn(name = "job_id"))
    private List<JobStatusHistory> statusHistory = new ArrayList<>();

    public Long getId() { return id; }
    public User getCustomer() { return customer; }
    public void setCustomer(User customer) { this.customer = customer; }
    public Trade getTrade() { return trade; }
    public void setTrade(Trade trade) { this.trade = trade; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getArea() { return area; }
    public void setArea(String area) { this.area = area; }
    public String getStreetAddress() { return streetAddress; }
    public void setStreetAddress(String streetAddress) { this.streetAddress = streetAddress; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public void setLocation(Double latitude, Double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }
    public JobStatus getStatus() { return status; }
    public void setStatus(JobStatus status) {
        if (this.status != status) {
            JobStatusHistory history = new JobStatusHistory();
            history.setStatus(status);
            this.statusHistory.add(history);
        }
        this.status = status;
    }
    public Instant getCreatedAt() { return createdAt; }
    public List<String> getPhotos() { return photos; }
    public List<JobStatusHistory> getStatusHistory() { return statusHistory; }
}
