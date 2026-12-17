package ma.youcode.affiliatlink.affiliate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ma.youcode.affiliatlink.auth.enums.Role;
import ma.youcode.affiliatlink.common.BudgetEpuise;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@RecordApplicationEvents
class BudgetCommissionIT extends AffiliateHttpSupport {
    @Autowired MockMvc mvc;
    @Autowired ApplicationEvents events;

    @Test
    void saleAndReplayCreateOnePendingCommissionAndReserveFiftyMad() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        var click = click(join(account(Role.PUBLISHER), campaign).get("code").asText());
        // Act
        body(postback(owner, click, "CMD-1001", "SALE", null), 201);
        body(postback(owner, click, "CMD-1001", "SALE", null), 200);
        // Assert
        assertThat(committed(campaign.id())).isEqualByComparingTo("50.00");
        assertThat(new BigDecimal("1000").subtract(committed(campaign.id())))
                .isEqualByComparingTo("950");
        assertThat(
                        jdbc.queryForList(
                                "select c.status from affiliate_commissions c join"
                                    + " affiliate_conversions cv on cv.id=c.conversion_id where"
                                    + " cv.advertiser_id=?",
                                String.class,
                                owner.profileId()))
                .containsExactly("EN_ATTENTE");
    }

    @Test
    void cpcChargesOnlyBillableClicksAndSignalsInsufficientRemainder() throws Exception {
        // Arrange
        var campaign = campaign(account(Role.ADVERTISER), "CPC", "1000", "400");
        String code = join(account(Role.PUBLISHER), campaign).get("code").asText();
        // Act
        visitor(code, "192.0.2.1");
        visitor(code, "192.0.2.1");
        assertThat(committed(campaign.id())).isEqualByComparingTo("400");
        visitor(code, "192.0.2.2");
        // Assert
        assertThat(committed(campaign.id())).isEqualByComparingTo("800");
        assertThat(
                        events.stream(BudgetEpuise.class)
                                .filter(event -> event.campaignId().equals(campaign.id()))
                                .count())
                .isEqualTo(1);
    }

    @Test
    void twoConcurrentOrdersCannotSpendTheLastFiftyMadTwice() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var campaign = campaign(owner, "CPA_FIXED", "1000", "50");
        var click = click(join(account(Role.PUBLISHER), campaign).get("code").asText());
        for (int i = 1; i <= 19; i++) body(postback(owner, click, "FILL-" + i, "SALE", null), 201);
        assertThat(committed(campaign.id())).isEqualByComparingTo("950");
        // Act
        var statuses =
                parallel(
                        () -> postback(owner, click, "RACE-A", "SALE", null).statusCode(),
                        () -> postback(owner, click, "RACE-B", "SALE", null).statusCode());
        // Assert
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(committed(campaign.id())).isEqualByComparingTo("1000");
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_conversions where advertiser_id=?",
                                Integer.class,
                                owner.profileId()))
                .isEqualTo(20);
    }

    @Test
    void concurrentReplayCreatesOneCommissionAndBudgetReservation() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var campaign = campaign(owner, "CPA_FIXED", "50", "50");
        var click = click(join(account(Role.PUBLISHER), campaign).get("code").asText());
        // Act
        var statuses =
                parallel(
                        () -> postback(owner, click, "LAST-SAME", "SALE", null).statusCode(),
                        () -> postback(owner, click, "LAST-SAME", "SALE", null).statusCode());
        // Assert
        assertThat(statuses).containsExactlyInAnyOrder(201, 200);
        assertThat(committed(campaign.id())).isEqualByComparingTo("50");
    }

    @ParameterizedTest
    @CsvSource({
        "CPL,SIGNUP,20,0,20.00",
        "CPA_PERCENT,SALE,10,123.45,12.35",
        "CPA_PERCENT,SALE,0,123.45,0.00"
    })
    void calculatesAllApplicablePayoutModels(
            String model, String type, String payout, String sale, String expected)
            throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var campaign = campaign(owner, model, "1000", payout);
        var click = click(join(account(Role.PUBLISHER), campaign).get("code").asText());
        // Act
        body(
                postback(
                        owner,
                        click,
                        "CALC",
                        type,
                        model.equals("CPL") ? null : new BigDecimal(sale)),
                201);
        // Assert
        assertThat(committed(campaign.id())).isEqualByComparingTo(expected);
    }

    @Test
    void unfundedClickRollsBackAndMissingPercentageAmountIs400() throws Exception {
        // Arrange
        var owner = account(Role.ADVERTISER);
        var publisher = account(Role.PUBLISHER);
        var cpc = campaign(owner, "CPC", "100", "400");
        var participation = join(publisher, cpc);
        // Act / Assert
        assertThat(
                        request("GET", "/r/" + participation.get("code").asText(), null, null)
                                .statusCode())
                .isEqualTo(404);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from affiliate_clicks where participation_id=?",
                                Integer.class,
                                participation.get("id").asLong()))
                .isZero();
        var percent = campaign(owner, "CPA_PERCENT", "1000", "10");
        var click = click(join(publisher, percent).get("code").asText());
        assertThat(postback(owner, click, "MISSING-AMOUNT", "SALE", null).statusCode())
                .isEqualTo(400);
        assertThat(committed(percent.id())).isZero();
    }

    private void visitor(String code, String ip) throws Exception {
        mvc.perform(
                        get("/r/" + code)
                                .with(
                                        request -> {
                                            request.setRemoteAddr(ip);
                                            return request;
                                        }))
                .andExpect(status().isFound());
    }

    private BigDecimal committed(long campaignId) {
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
}
