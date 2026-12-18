package com.store.cms;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface HomepageSectionRepository extends JpaRepository<HomepageSection, Long> {
    List<HomepageSection> findAllByOrderByDisplayOrderAsc();
    Optional<HomepageSection> findBySectionKey(String sectionKey);
}
