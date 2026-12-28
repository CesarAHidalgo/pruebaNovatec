package co.novatec.products.application;
import co.novatec.products.api.*;
import co.novatec.products.domain.*;
import co.novatec.products.infrastructure.*;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class ProductServiceTest {
    @Mock ProductRepository repository;
    @Mock OutboxStore outbox;
    @InjectMocks ProductService service;
    ProductInput input(ProductType type, Currency currency) {
        return new ProductInput("P1", "Ahorro", type, "Producto de prueba", new BigDecimal("5"), new BigDecimal("100"), currency, ProductStatus.ACTIVE);
    }
    Product product(ProductStatus status) {
        return new Product("P1", "Ahorro", ProductType.SAVINGS_ACCOUNT, "Descripción", new BigDecimal("5"), new BigDecimal("100"), Currency.COP, status);
    }
    @Test void createsValidProduct() {
        when(repository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var result = service.create(input(ProductType.SAVINGS_ACCOUNT, Currency.COP));
        assertThat(result.code()).isEqualTo("P1");
        assertThat(result.createdAt()).isNotNull();
        verifyNoInteractions(outbox);
    }
    @Test void rejectsDuplicateCode() {
        when(repository.existsById("P1")).thenReturn(true);
        assertThatThrownBy(() -> service.create(input(ProductType.CDT, Currency.COP)))
            .isInstanceOf(ApiException.class).hasMessageContaining("ya existe");
        verify(repository, never()).saveAndFlush(any());
    }
    @Test void rejectsUsdCheckingAccount() {
        assertThatThrownBy(() -> service.create(input(ProductType.CHECKING_ACCOUNT, Currency.USD)))
            .isInstanceOf(ApiException.class).hasMessageContaining("USD");
        verifyNoInteractions(repository);
    }
    @Test void allowsUsdCdt() {
        when(repository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        assertThat(service.create(input(ProductType.CDT, Currency.USD)).currency()).isEqualTo(Currency.USD);
    }
    @Test void cannotChangeCode() {
        when(repository.findById("P2")).thenReturn(Optional.of(product(ProductStatus.ACTIVE)));
        assertThatThrownBy(() -> service.update("P2", input(ProductType.SAVINGS_ACCOUNT, Currency.COP)))
            .hasMessageContaining("código");
    }
    @Test void cannotUpdateInactiveProduct() {
        when(repository.findById("P1")).thenReturn(Optional.of(product(ProductStatus.INACTIVE)));
        assertThatThrownBy(() -> service.update("P1", input(ProductType.SAVINGS_ACCOUNT, Currency.COP)))
            .hasMessageContaining("Reactive");
    }
    @Test void updateMustUseExplicitStatusOperation() {
        when(repository.findById("P1")).thenReturn(Optional.of(product(ProductStatus.ACTIVE)));
        var in = input(ProductType.CDT, Currency.COP);
        var inactive = new ProductInput(in.code(), in.name(), in.type(), in.description(), in.annualRate(), in.minimumAmount(), in.currency(), ProductStatus.INACTIVE);
        assertThatThrownBy(() -> service.update("P1", inactive)).hasMessageContaining("operación de estado");
    }
    @Test void deactivationWritesOutboxAfterFlush() {
        Product p = spy(product(ProductStatus.ACTIVE));
        when(p.getVersion()).thenReturn(1L);
        when(repository.findById("P1")).thenReturn(Optional.of(p));
        assertThat(service.changeStatus("P1", ProductStatus.INACTIVE).status()).isEqualTo(ProductStatus.INACTIVE);
        var ordered = inOrder(repository, outbox);
        ordered.verify(repository).saveAndFlush(p);
        ordered.verify(outbox).recordDeactivation("P1", 1L);
    }
    @Test void repeatedDeactivationDoesNotPublishAgain() {
        when(repository.findById("P1")).thenReturn(Optional.of(product(ProductStatus.INACTIVE)));
        service.changeStatus("P1", ProductStatus.INACTIVE);
        verifyNoInteractions(outbox);
        verify(repository, never()).saveAndFlush(any());
    }
    @Test void reactivationIsAllowed() {
        Product p = product(ProductStatus.INACTIVE);
        when(repository.findById("P1")).thenReturn(Optional.of(p));
        assertThat(service.changeStatus("P1", ProductStatus.ACTIVE).status()).isEqualTo(ProductStatus.ACTIVE);
        verifyNoInteractions(outbox);
    }
    @Test void invalidRateRangeFails() {
        assertThatThrownBy(() -> service.list(null, null, BigDecimal.TEN, BigDecimal.ONE, 0, 20)).hasMessageContaining("rango");
    }
    @Test void missingProductReturnsNotFound() {
        assertThatThrownBy(() -> service.get("MISSING")).isInstanceOf(ApiException.class).hasMessageContaining("no encontrado");
    }
}
