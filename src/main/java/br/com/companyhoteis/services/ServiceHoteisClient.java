package br.com.companyhoteis.services;

import br.com.companyhoteis.domain.Endereco;
import br.com.companyhoteis.domain.Hotel;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class ServiceHoteisClient {
    private final RestClient client;

    public ServiceHoteisClient(RestClient.Builder builder, @Value("${services.hotel.host}") String host) {
        client = builder.baseUrl(host).build();
    }

    public void salvarHotel(Hotel hotel) {
        client.post().uri("/hotel").body(hotel).retrieve().toBodilessEntity();
    }

    public List<Hotel> listarHoteis() {
        return required(client.get().uri("/hotel/listar").retrieve().body(Hoteis.class)).hoteis();
    }

    public Hotel detalhes(long id) {
        return required(client.get().uri("/hotel/{id}", id).retrieve().body(Hotel.class));
    }

    public List<Endereco> enderecos(long hotelId) {
        return required(client.get().uri("/hotel/{id}/enderecos", hotelId)
                .retrieve().body(Enderecos.class)).enderecos();
    }

    public Endereco endereco(long id) {
        return required(client.get().uri("/hotel/{id}/get-endereco", id).retrieve().body(Endereco.class));
    }

    public void salvarEndereco(Endereco endereco) {
        client.post().uri("/hotel/endereco").body(endereco).retrieve().toBodilessEntity();
    }

    public void atualizarEndereco(Endereco endereco) {
        client.post().uri("/hotel/editar-endereco").body(endereco).retrieve().toBodilessEntity();
    }

    private static <T> T required(T value) {
        if (value == null) {
            throw new RestClientException("Empty ServiceHoteis response");
        }
        return value;
    }

    private record Hoteis(List<Hotel> hoteis) {
        Hoteis {
            hoteis = hoteis == null ? List.of() : List.copyOf(hoteis);
        }
    }

    private record Enderecos(List<Endereco> enderecos) {
        Enderecos {
            enderecos = enderecos == null ? List.of() : List.copyOf(enderecos);
        }
    }
}
