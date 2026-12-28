package co.novatec.applications.application;
import co.novatec.applications.api.*;
import co.novatec.applications.domain.*;
import co.novatec.applications.infrastructure.*;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {
    @Mock ApplicationRepository repository;
    @Mock ProductGateway products;
    @Mock ProductLifecycleStore lifecycle;
    @InjectMocks ApplicationService service;
    ApplicationInput input() { return new ApplicationInput("123456", "P1", new BigDecimal("100"), Currency.COP); }
    ProductGateway.ProductSnapshot snapshot(String status, Currency currency, String minimum, long version) {
        return new ProductGateway.ProductSnapshot("P1", status, currency, new BigDecimal(minimum), version);
    }
    void saving() { when(repository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0)); }
    @Test void equalMinimumCreatesPending() {
        saving(); when(products.find("P1")).thenReturn(Optional.of(snapshot("ACTIVE", Currency.COP, "100", 1)));
        assertThat(service.create(input()).status()).isEqualTo(ApplicationStatus.PENDING);
    }
    @Test void nonexistentProductIsPersistedAsRejected() {
        saving(); when(products.find("P1")).thenReturn(Optional.empty());
        var result = service.create(input());
        assertThat(result.status()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(result.rejectionReason()).isEqualTo("producto no encontrado");
    }
    @Test void inactiveProductRejected() {
        saving(); when(products.find("P1")).thenReturn(Optional.of(snapshot("INACTIVE", Currency.COP, "100", 1)));
        assertThat(service.create(input()).rejectionReason()).isEqualTo("producto desactivado");
    }
    @Test void insufficientAmountRejected() {
        saving(); when(products.find("P1")).thenReturn(Optional.of(snapshot("ACTIVE", Currency.COP, "101", 1)));
        assertThat(service.create(input()).rejectionReason()).contains("monto");
    }
    @Test void mismatchedCurrencyRejected() {
        saving(); when(products.find("P1")).thenReturn(Optional.of(snapshot("ACTIVE", Currency.USD, "100", 1)));
        assertThat(service.create(input()).rejectionReason()).contains("moneda");
    }
    @Test void deactivationArrivingBeforeInsertIsNotMissed() {
        saving(); when(products.find("P1")).thenReturn(Optional.of(snapshot("ACTIVE", Currency.COP, "100", 1)));
        when(lifecycle.lock("P1")).thenReturn(2L);
        assertThat(service.create(input()).rejectionReason()).isEqualTo("producto desactivado");
    }
    @Test void newGenerationAfterReactivationCanBePending() {
        saving(); when(products.find("P1")).thenReturn(Optional.of(snapshot("ACTIVE", Currency.COP, "100", 3)));
        when(lifecycle.lock("P1")).thenReturn(2L);
        assertThat(service.create(input()).status()).isEqualTo(ApplicationStatus.PENDING);
    }
    @Test void duplicatePendingIsConflict() {
        when(products.find("P1")).thenReturn(Optional.of(snapshot("ACTIVE", Currency.COP, "100", 1)));
        when(repository.existsByCustomerDocumentAndProductCodeAndStatus("123456", "P1", ApplicationStatus.PENDING)).thenReturn(true);
        assertThatThrownBy(() -> service.create(input())).hasMessageContaining("ya tiene");
        verify(repository, never()).saveAndFlush(any());
    }
    @Test void unavailableProductsDoesNotSaveAnything() {
        when(products.find("P1")).thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Intente más tarde"));
        assertThatThrownBy(() -> service.create(input())).isInstanceOf(ApiException.class);
        verifyNoInteractions(repository, lifecycle);
    }
    @Test void pendingApplicationCanBeApproved() {
        saving(); Application a = new Application("123456", "P1", BigDecimal.TEN, Currency.COP, 1L, null);
        when(repository.findById(a.getId())).thenReturn(Optional.of(a));
        when(products.find("P1")).thenReturn(Optional.of(snapshot("ACTIVE", Currency.COP, "100", 1)));
        assertThat(service.approve(a.getId()).status()).isEqualTo(ApplicationStatus.APPROVED);
    }
    @Test void rejectedApplicationCannotBeApproved() {
        Application a = new Application("123456", "P1", BigDecimal.TEN, Currency.COP, 1L, "producto desactivado");
        when(repository.findById(a.getId())).thenReturn(Optional.of(a));
        assertThatThrownBy(() -> service.approve(a.getId())).hasMessageContaining("pendiente");
        verifyNoInteractions(products);
    }
    @Test void approvalFailsWhenProductsUnavailable() {
        Application a = new Application("123456", "P1", BigDecimal.TEN, Currency.COP, 1L, null);
        when(repository.findById(a.getId())).thenReturn(Optional.of(a));
        when(products.find("P1")).thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Intente más tarde"));
        assertThatThrownBy(() -> service.approve(a.getId())).isInstanceOf(ApiException.class);
        assertThat(a.getStatus()).isEqualTo(ApplicationStatus.PENDING);
        verify(repository, never()).saveAndFlush(any());
    }
}
