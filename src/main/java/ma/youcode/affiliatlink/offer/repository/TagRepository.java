
package ma.youcode.affiliatlink.offer.repository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import ma.youcode.affiliatlink.offer.entity.Tag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TagRepository extends JpaRepository<Tag, Long> {

    Optional<Tag> findByName(String name);

    @Modifying
    @Query(value =
            "insert into offer_tags(name) values (:name) on conflict (name) do nothing", nativeQuery = true)
    void insertIfAbsent(String name);
}
