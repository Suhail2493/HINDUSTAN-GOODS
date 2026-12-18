package com.store.cms;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BannerRepository extends JpaRepository<Banner, Long> {
    List<Banner> findByActiveTrueOrderByDisplayOrderAscIdAsc();
    List<Banner> findAllByOrderByDisplayOrderAscIdAsc();
    long countByImageObjectKey(String objectKey);
}
