package fr.cnrs.opentheso.shared.service;

import fr.cnrs.opentheso.shared.repository.PlatformHomeQueryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnalyticsCodeServiceTest {

    private PlatformHomeQueryRepository repository;
    private AnalyticsCodeService service;

    @BeforeEach
    void setUp() {
        repository = mock(PlatformHomeQueryRepository.class);
        service = new AnalyticsCodeService(repository);
    }

    @Test
    void currentReadsTheCodeOnceAndTrimsIt() {
        when(repository.findGoogleAnalyticsCode()).thenReturn(Optional.of("  <script>x</script>\n"));

        assertEquals("<script>x</script>", service.current());
        assertEquals("<script>x</script>", service.current());
        verify(repository, times(1)).findGoogleAnalyticsCode();
    }

    @Test
    void currentIsEmptyWhenNothingIsStored() {
        when(repository.findGoogleAnalyticsCode()).thenReturn(Optional.empty());

        assertEquals("", service.current());
    }

    @Test
    void currentIsEmptyAndRetriedLaterWhenTheDatabaseFails() {
        when(repository.findGoogleAnalyticsCode())
                .thenThrow(new DataAccessResourceFailureException("down"))
                .thenReturn(Optional.of("<script>x</script>"));

        assertEquals("", service.current());
        assertEquals("<script>x</script>", service.current());
    }

    @Test
    void saveStoresTheTrimmedCodeAndReplacesTheKeptValue() {
        when(repository.findGoogleAnalyticsCode()).thenReturn(Optional.of("<script>old</script>"));
        service.current();

        service.save("  <script>new</script> ");

        verify(repository).saveGoogleAnalyticsCode("<script>new</script>");
        assertEquals("<script>new</script>", service.current());
    }

    @Test
    void saveRefusesATooLongCode() {
        String code = "x".repeat(AnalyticsCodeService.MAX_LENGTH + 1);

        assertThrows(IllegalArgumentException.class, () -> service.save(code));
        verify(repository, never()).saveGoogleAnalyticsCode(any());
    }
}
