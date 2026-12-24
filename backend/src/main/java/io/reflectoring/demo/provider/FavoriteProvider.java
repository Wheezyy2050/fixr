package io.reflectoring.demo.provider;

import io.reflectoring.demo.user.User;
import jakarta.persistence.*;

@Entity
@Table(name = "favorite_providers", uniqueConstraints = @UniqueConstraint(columnNames = {"customer_id", "provider_id"}))
public class FavoriteProvider {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "customer_id")
    private User customer;

    @ManyToOne(optional = false)
    @JoinColumn(name = "provider_id")
    private ProviderProfile provider;

    public Long getId() { return id; }
    public User getCustomer() { return customer; }
    public void setCustomer(User customer) { this.customer = customer; }
    public ProviderProfile getProvider() { return provider; }
    public void setProvider(ProviderProfile provider) { this.provider = provider; }
}
