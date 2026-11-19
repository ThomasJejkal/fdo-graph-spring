package edu.kit.datamanager.fdograph.api.web;

import edu.kit.datamanager.fdograph.api.rdf.RdfFormats;
import edu.kit.datamanager.fdograph.api.rdf.RdfModelHttpMessageConverter;
import org.springframework.boot.http.converter.autoconfigure.ServerHttpMessageConvertersCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
public class WebConfiguration implements WebMvcConfigurer {

    @Bean
    ServerHttpMessageConvertersCustomizer rdfMessageConverter() {
        return builder -> builder.addCustomConverter(new RdfModelHttpMessageConverter());
    }

    /** The Accept header decides, with {@code ?format=ttl|rdf|jsonld|nt|nq|trig|rj} as an override. */
    @Override
    public void configureContentNegotiation(ContentNegotiationConfigurer configurer) {
        configurer.favorParameter(true).parameterName("format");
        RdfFormats.shortNames().forEach(configurer::mediaType);
    }
}