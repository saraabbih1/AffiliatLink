
package ma.youcode.affiliatlink.profile;

import java.util.List;

public interface ProfileApi {

    boolean isAdvertiserActive(Long advertiserId);

    boolean advertiserExists(Long advertiserId);

    List<String> findActivePublisherEmails();

    void requireActiveAdvertiser(Long advertiserId);
}
