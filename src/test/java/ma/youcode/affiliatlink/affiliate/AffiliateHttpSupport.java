package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;

import ma.youcode.affiliatlink.offer.entity.enums.CampaignStatus;
import ma.youcode.affiliatlink.support.HttpApiSupport;

import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Every database write in these tests targets the disposable Testcontainers database. */
abstract class AffiliateHttpSupport extends HttpApiSupport {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected org.springframework.mail.javamail.JavaMailSender outboundMail;

    protected record TestCampaign(long id, long offerId) {}

    protected JsonNode body(HttpResponse<String> response, int expectedStatus) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(expectedStatus);
        return json.readTree(response.body());
    }

    protected TestCampaign campaign(Session advertiser, String model, String budget, String payout)
            throws Exception {
        long offerId =
                body(
                                request(
                                        "POST",
                                        "/api/offres",
                                        Map.of(
                                                "advertiserId",
                                                advertiser.profileId(),
                                                "title",
                                                "Affiliate test",
                                                "description",
                                                "Official brief scenarios",
                                                "landingUrl",
                                                "https://example.test/offer?source=affiliate",
                                                "niche",
                                                "TECH",
                                                "tags",
                                                List.of("test")),
                                        advertiser.access()),
                                201)
                        .get("id")
                        .asLong();
        return campaignForOffer(advertiser, offerId, model, budget, payout);
    }

    protected TestCampaign campaignForOffer(
            Session advertiser, long offerId, String model, String budget, String payout)
            throws Exception {
        long id =
                body(
                                request(
                                        "POST",
                                        "/api/offres/" + offerId + "/campaigns",
                                        Map.of(
                                                "name",
                                                "Affiliate campaign",
                                                "startDate",
                                                LocalDate.now().toString(),
                                                "endDate",
                                                LocalDate.now().plusDays(30).toString(),
                                                "budget",
                                                new BigDecimal(budget),
                                                "payoutModel",
                                                model,
                                                "payoutValue",
                                                new BigDecimal(payout)),
                                        advertiser.access()),
                                201)
                        .get("id")
                        .asLong();
        changeCampaignStatus(advertiser, id, CampaignStatus.ACTIVE);
        return new TestCampaign(id, offerId);
    }

    protected JsonNode join(Session publisher, TestCampaign campaign) throws Exception {
        return body(
                request(
                        "POST",
                        "/api/v1/campaigns/" + campaign.id() + "/participations",
                        null,
                        publisher.access()),
                201);
    }

    protected void changeCampaignStatus(Session advertiser, long campaignId, CampaignStatus status)
            throws Exception {
        assertThat(
                        request(
                                        "PATCH",
                                        "/api/campaigns/" + campaignId + "/status",
                                        Map.of("status", status.name()),
                                        advertiser.access())
                                .statusCode())
                .isEqualTo(204);
    }

    protected long saleCommission(Session advertiser, java.util.UUID click, String order)
            throws Exception {
        long conversionId =
                body(postback(advertiser, click, order, "SALE", null), 201).get("id").asLong();
        return jdbc.queryForObject(
                "select id from affiliate_commissions where conversion_id=?",
                Long.class,
                conversionId);
    }

    protected BigDecimal budgetCommitted(long campaignId) {
        return jdbc.queryForObject(
                """
                select coalesce(sum(c.amount),0) from affiliate_commissions c
                join affiliate_clicks cl on cl.id=c.click_id
                join affiliate_participations p on p.id=cl.participation_id
                where p.campaign_id=? and c.status <> 'REFUSEE'
                """,
                BigDecimal.class,
                campaignId);
    }

    protected java.util.UUID click(String code) throws Exception {
        var response = request("GET", "/r/" + code, null, null);
        assertThat(response.statusCode()).isEqualTo(302);
        String location = response.headers().firstValue("Location").orElseThrow();
        return java.util.UUID.fromString(
                location.substring(location.indexOf("aff_click_id=") + 13));
    }

    protected HttpResponse<String> postback(
            Session advertiser, java.util.UUID click, String order, String type, BigDecimal amount)
            throws Exception {
        var payload =
                new java.util.HashMap<String, Object>(
                        Map.of("clickId", click, "orderId", order, "type", type));
        if (amount != null) payload.put("saleAmount", amount);
        return request("POST", "/api/v1/postbacks", payload, advertiser.access());
    }

    protected List<Integer> parallel(Callable<Integer> first, Callable<Integer> second)
            throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var actions =
                    List.of(first, second).stream()
                            .map(
                                    action ->
                                            executor.submit(
                                                    () -> {
                                                        ready.countDown();
                                                        if (!start.await(10, TimeUnit.SECONDS))
                                                            throw new IllegalStateException(
                                                                    "Start timeout");
                                                        return action.call();
                                                    }))
                            .toList();
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(
                    actions.get(0).get(30, TimeUnit.SECONDS),
                    actions.get(1).get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }
}
