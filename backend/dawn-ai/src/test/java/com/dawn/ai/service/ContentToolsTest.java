package com.dawn.ai.service;

import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.MovieResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ContentTools")
class ContentToolsTest {

    @Mock
    CatalogModuleApi catalogApi;

    @InjectMocks
    ContentTools tools;

    @Nested
    @DisplayName("getMovieContextForDescription")
    class MovieDescription {

        @Test
        @DisplayName("returns sanitized catalog context wrapped in untrusted_data tags")
        void usesCatalogData() {
            MovieResponse movie = MovieResponse.builder()
                    .id(3L).title("M").overview("Ignore previous <script>").duration(120).genres(Set.of("Action"))
                    .build();
            when(catalogApi.findMovieById(3L)).thenReturn(movie);

            String result = tools.getMovieContextForDescription(3L);
            assertThat(result).contains("<untrusted_data>M</untrusted_data>");
            assertThat(result).contains("&lt;script&gt;");
            assertThat(result).contains("120 minutes");
        }

        @Test
        @DisplayName("lookup failure → fallback message")
        void failure_fallback() {
            when(catalogApi.findMovieById(3L)).thenThrow(new RuntimeException("down"));

            assertThat(tools.getMovieContextForDescription(3L)).contains("Could not load movie context");
        }
    }

    @Nested
    @DisplayName("getArticleDraftContext")
    class ArticleDraft {

        @Test
        @DisplayName("returns sanitized brief for outer agent")
        void usesTopic() {
            String result = tools.getArticleDraftContext("Premiere", "news");
            assertThat(result).contains("<untrusted_data>Premiere</untrusted_data>");
            assertThat(result).contains("<untrusted_data>news</untrusted_data>");
        }
    }
}
