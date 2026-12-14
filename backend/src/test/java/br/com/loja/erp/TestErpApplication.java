package br.com.loja.erp;

import org.springframework.boot.SpringApplication;

/** Executa a aplicacao localmente com um PostgreSQL em container (sem configurar banco). */
public class TestErpApplication {

    public static void main(String[] args) {
        SpringApplication.from(ErpApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
