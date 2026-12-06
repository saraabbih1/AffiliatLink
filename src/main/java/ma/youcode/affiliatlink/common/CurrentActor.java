package ma.youcode.affiliatlink.common;

/** Identity contract for business services; implementations must use trusted authentication. */
public interface CurrentActor {
    Long requireAdvertiserProfileId();

    void requireOwnership(Long advertiserId);
}
