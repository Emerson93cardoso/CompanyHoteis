package br.com.companyhoteis.services;

import br.com.companyhoteis.domain.Endereco;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EnderecoService {
    private final ServiceHoteisClient client;

    public EnderecoService(ServiceHoteisClient client) {
        this.client = client;
    }

    public Endereco buscar(Long hotelId, Long id) {
        if (id == null || hotelId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Endereco atual = client.endereco(id);
        if (!Objects.equals(id, atual.getId()) || !Objects.equals(hotelId, atual.getIdHotel())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return atual;
    }

    public void atualizar(Endereco endereco) {
        buscar(endereco.getIdHotel(), endereco.getId());
        client.atualizarEndereco(endereco);
    }
}
