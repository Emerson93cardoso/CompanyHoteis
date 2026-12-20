package br.com.companyhoteis.controllers;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.ModelAndView;

@ControllerAdvice
public class ServiceErrorHandler {
    private static final Logger log = LoggerFactory.getLogger(ServiceErrorHandler.class);

    @ExceptionHandler(RestClientException.class)
    ModelAndView handle(RestClientException error) {
        HttpStatus status = switch (error) {
            case HttpClientErrorException.NotFound ignored -> HttpStatus.NOT_FOUND;
            case HttpClientErrorException.BadRequest ignored -> HttpStatus.BAD_REQUEST;
            case ResourceAccessException ignored -> HttpStatus.SERVICE_UNAVAILABLE;
            default -> HttpStatus.BAD_GATEWAY;
        };
        log.warn("ServiceHoteis request failed: {} ({})", error.getClass().getSimpleName(), status.value());
        return new ModelAndView("views/erro", status);
    }
}
