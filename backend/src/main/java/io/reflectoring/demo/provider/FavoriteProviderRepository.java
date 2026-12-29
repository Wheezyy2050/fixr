package io.reflectoring.demo.provider;

import io.reflectoring.demo.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FavoriteProviderRepository extends JpaRepository<FavoriteProvider, Long> {
    Optional<FavoriteProvider> findByCustomerAndProvider(User customer, ProviderProfile provider);
    List<FavoriteProvider> findByCustomerOrderByIdDesc(User customer);
    List<FavoriteProvider> findByProvider(ProviderProfile provider);
    boolean existsByCustomerAndProvider(User customer, ProviderProfile provider);
}
