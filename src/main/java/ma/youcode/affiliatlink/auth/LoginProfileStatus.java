package ma.youcode.affiliatlink.auth;

public interface LoginProfileStatus {

    boolean isActive(Long profileId);

    boolean isPendingPublisher(Long profileId);
}
