package se.wikicap.service;

import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import se.wikicap.client.nobel.NobelClient;
import se.wikicap.client.nobel.WikipediaNobelMetaClient;
import se.wikicap.dto.nobel.NobelResponse;
import se.wikicap.dto.nobel.WikipediaMetadata;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * NobelService against the real Nobel Prize API response for 2020, recorded on 2026-12-01 from
 * {@code https://api.nobelprize.org/2.1/nobelPrizes?nobelPrizeYear=2020}, the URL
 * NobelClient.fetchNobelPrizesByYear builds. Its Peace prize went to an organisation, the World Food
 * Programme (laureate 994), which has an {@code orgName} and no {@code knownName}.
 */
class NobelServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String WFP_URL = "https://en.wikipedia.org/wiki/World_Food_Programme";

    @Test
    void keepsOrganisationNameWhenWikipediaEnrichesLaureate() {
        NobelResponse.Laureate peace = peaceLaureate(Mono.just(
                new WikipediaMetadata("https://example.org/wfp.png", "Italy", "https://example.org/it.svg")));
        assertThat(peace.wikiURL()).isEqualTo(WFP_URL); // the metadata .map rebuild ran
        assertThat(peace.knownName()).isNull();
        assertThat(peace.orgName().en()).isEqualTo("World Food Programme");
    }

    @Test
    void keepsOrganisationNameWhenWikipediaHasNoMetadata() {
        NobelResponse.Laureate peace = peaceLaureate(Mono.empty());
        assertThat(peace.wikiURL()).isEqualTo(WFP_URL); // the defaultIfEmpty rebuild ran
        assertThat(peace.orgName().en()).isEqualTo("World Food Programme");
    }

    /** The 2020 Peace laureate after enrichment, with Wikipedia serving the given metadata for it. */
    private static NobelResponse.Laureate peaceLaureate(Mono<WikipediaMetadata> metadata) {
        NobelClient client = mock(NobelClient.class);
        when(client.fetchNobelPrizesByYear(2020)).thenReturn(Mono.just(recordedPrizes()));
        when(client.fetchLaureateWikipediaUrl(anyString())).thenReturn(Mono.just(""));
        when(client.fetchLaureateWikipediaUrl("994")).thenReturn(Mono.just(WFP_URL));
        WikipediaNobelMetaClient wiki = mock(WikipediaNobelMetaClient.class);
        when(wiki.fetchWikipediaMetadata(WFP_URL)).thenReturn(metadata);

        NobelResponse response = new NobelService(client, wiki).getNobelPrizesByYear(2020).block();

        return response.nobelPrizes().stream()
                .filter(prize -> prize.category().en().equals("Peace"))
                .findFirst().orElseThrow()
                .laureates().getFirst();
    }

    private static NobelResponse recordedPrizes() {
        try (InputStream in = NobelServiceTest.class.getResourceAsStream("/nobel/2020-nobelPrizes.json")) {
            return JSON.readValue(in, NobelResponse.class);
        } catch (IOException e) {
            throw new IllegalStateException("2020-nobelPrizes.json", e);
        }
    }
}
