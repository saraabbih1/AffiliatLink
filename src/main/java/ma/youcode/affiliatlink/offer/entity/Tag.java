
package ma.youcode.affiliatlink.offer.entity;

import ma.youcode.affiliatlink.common.InvalidRequestException;

import java.util.Set;
import java.util.HashSet;

import jakarta.persistence.*;

import java.util.Locale;
import java.util.Objects;

@Entity
@Table(name = "offer_tags", uniqueConstraints = {
        @UniqueConstraint(columnNames = "name")
})
public class Tag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @ManyToMany(mappedBy = "tags")
    private Set<Offer> offers = new HashSet<>();

    public Set<Offer> getOffers() {
        return offers;
    }

    protected Tag() {
    }

    public Tag(String name) {
        Objects.requireNonNull(name, "Tag name cannot be null");

        String normalizedName = name.trim().toLowerCase(Locale.ROOT);

        if (normalizedName.isBlank()) {
            throw new InvalidRequestException("tags", "Tag name cannot be blank");
        }

        if (normalizedName.length() > 50) {
            throw new InvalidRequestException("tags", "Tag name cannot exceed 50 characters");
        }

        this.name = normalizedName;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
