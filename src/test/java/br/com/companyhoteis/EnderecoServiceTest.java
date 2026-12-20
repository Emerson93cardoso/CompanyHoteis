package br.com.companyhoteis;

import br.com.companyhoteis.domain.Endereco;
import br.com.companyhoteis.services.EnderecoService;
import br.com.companyhoteis.services.ServiceHoteisClient;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class EnderecoServiceTest {
    private final ServiceHoteisClient client = mock(ServiceHoteisClient.class);
    private final EnderecoService service = new EnderecoService(client);

    @Test
    void rejectsMissingAddressIdBeforeCallingApi() {
        Endereco form = new Endereco();
        form.setIdHotel(7L);
        assertThatThrownBy(() -> service.atualizar(form))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
        verifyNoInteractions(client);
    }

    @Test
    void refusesToUpdateAnAddressFromAnotherHotel() {
        Endereco stored = address(8L);
        when(client.endereco(42L)).thenReturn(stored);
        assertThatThrownBy(() -> service.atualizar(address(7L)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
        verify(client, never()).atualizarEndereco(any());
    }

    @Test
    void forwardsEditedValuesAfterCheckingOwnership() {
        when(client.endereco(42L)).thenReturn(address(7L));
        Endereco form = address(7L);
        form.setNumero(123);
        service.atualizar(form);
        verify(client).atualizarEndereco(form);
    }

    private Endereco address(long hotel) {
        Endereco endereco = new Endereco();
        endereco.setId(42L);
        endereco.setIdHotel(hotel);
        return endereco;
    }
}
