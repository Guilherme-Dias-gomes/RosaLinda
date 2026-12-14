package br.com.loja.erp.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI erpOpenApi() {
        return new OpenAPI().info(new Info()
                .title("ERP Loja - API")
                .version("v1")
                .description("API REST do ERP. Autenticacao por cookie HttpOnly (POST /api/v1/auth/login). "
                        + "Operacoes de escrita exigem o cabecalho X-XSRF-TOKEN com o valor do cookie XSRF-TOKEN. "
                        + "Vendas, pagamentos e despesas exigem Idempotency-Key."));
    }
}
