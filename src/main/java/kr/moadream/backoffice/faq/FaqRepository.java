package kr.moadream.backoffice.faq;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface FaqRepository extends JpaRepository<Faq, String> {

    List<Faq> findAllByOrderByDisplayOrderAscIdAsc();

    @Modifying
    @Query(value = "LOCK TABLE faqs IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)
    void lockForAppend();

    @Query("select coalesce(max(f.displayOrder), -1) from Faq f")
    int maxDisplayOrder();
}
