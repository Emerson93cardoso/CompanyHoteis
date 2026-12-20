package br.com.companyhoteis.controllers;

import br.com.companyhoteis.domain.Endereco;
import br.com.companyhoteis.domain.Hotel;
import br.com.companyhoteis.services.EnderecoService;
import br.com.companyhoteis.services.ServiceHoteisClient;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.client.RestClientException;

@Controller
public class HotelController {
    private final ServiceHoteisClient client;
    private final EnderecoService enderecos;

    public HotelController(ServiceHoteisClient client, EnderecoService enderecos) {
        this.client = client;
        this.enderecos = enderecos;
    }

    @GetMapping("/hotel/cadastrar")
    public String cadastrarHotel(Model model) {
        model.addAttribute("hotel", new Hotel());
        return "views/cadastro-hotel";
    }

    @PostMapping("/hotel/cadastrar")
    public String salvarHotel(@Valid Hotel hotel, BindingResult result) {
        if (result.hasErrors()) {
            return "views/cadastro-hotel";
        }
        hotel.setId(null);
        client.salvarHotel(hotel);
        return "views/sucesso";
    }

    @GetMapping("/")
    public String inicio(Model model) {
        try {
            return catalogo(model, "inicio");
        } catch (RestClientException unavailable) {
            // Keep registration and navigation accessible during an API outage.
            model.addAttribute("indisponivel", true);
            return "index";
        }
    }

    @GetMapping("/hotel/listar")
    public String listarHoteis(Model model) {
        return catalogo(model, "hoteis");
    }

    @GetMapping("/favoritos")
    public String favoritos(Model model) {
        return catalogo(model, "favoritos");
    }

    private String catalogo(Model model, String pagina) {
        model.addAttribute("pagina", pagina);
        model.addAttribute("listaHoteis", client.listarHoteis());
        return "index";
    }

    @GetMapping("/hotel/{id}/detalhes")
    public String detalhesHotel(@PathVariable long id, Model model) {
        model.addAttribute("hotel", client.detalhes(id));
        model.addAttribute("listaEnderecos", client.enderecos(id));
        return "views/detalhes";
    }

    @GetMapping("/hotel/cadastrar/{id}/endereco")
    public String cadastroEndereco(@PathVariable long id, Model model) {
        Endereco endereco = new Endereco();
        endereco.setIdHotel(id);
        model.addAttribute("endereco", endereco);
        return "views/cadastro-endereco";
    }

    @PostMapping("/hotel/cadastrar/endereco")
    public String cadastroEndereco(@Valid Endereco endereco, BindingResult result, Model model) {
        if (result.hasErrors()) {
            return "views/cadastro-endereco";
        }
        endereco.setId(null);
        client.salvarEndereco(endereco);
        model.addAttribute("hotelId", endereco.getIdHotel());
        return "views/sucesso";
    }

    @GetMapping("/hotel/{id}/get-endereco/{idEnd}")
    public String getEndereco(@PathVariable long id, @PathVariable long idEnd, Model model) {
        model.addAttribute("endereco", enderecos.buscar(id, idEnd));
        return "views/editar-endereco";
    }

    @PostMapping("/hotel/get-endereco")
    public String updateEndereco(@Valid @ModelAttribute("endereco") Endereco endereco, BindingResult result) {
        if (result.hasErrors()) {
            return "views/editar-endereco";
        }
        enderecos.atualizar(endereco);
        return "redirect:/hotel/" + endereco.getIdHotel() + "/detalhes";
    }
}
