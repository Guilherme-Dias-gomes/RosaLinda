package br.com.loja.erp;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Testes 1 (cadastro/consulta de clientes) e 18 (filtros e paginacao). */
class CustomerIT extends IntegrationTest {

    @Test
    void cadastraEConsultaClientePorNomeETelefone() throws Exception {
        Session s = admin();
        String name = "Cliente " + UUID.randomUUID().toString().substring(0, 6);
        long id = id(postAs(s, "/api/v1/customers", """
                {"name":"%s","phone":"(21) 97777-1234","email":"Cliente@Exemplo.com","cpf":"529.982.247-25"}
                """.formatted(name)).andExpect(status().isCreated()));

        getAs(s, "/api/v1/customers/" + id).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.email").value("cliente@exemplo.com"))
                .andExpect(jsonPath("$.cpf").value("52998224725"));

        getAs(s, "/api/v1/customers?q=" + name.substring(8)).andExpect(jsonPath("$.content[0].id").value(id));
        getAs(s, "/api/v1/customers?q=977771234").andExpect(jsonPath("$.content[0].id").value(id));
    }

    @Test
    void rejeitaCpfInvalidoECamposObrigatorios() throws Exception {
        Session s = admin();
        postAs(s, "/api/v1/customers", "{\"name\":\"X\",\"cpf\":\"111.111.111-11\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CPF_INVALIDO"));
        postAs(s, "/api/v1/customers", "{\"name\":\"\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDACAO"))
                .andExpect(jsonPath("$.fields[0].field").value("name"));
    }

    @Test
    void paginacaoFiltrosEOrdenacaoControlada() throws Exception {
        Session s = admin();
        String tag = "Pag" + UUID.randomUUID().toString().substring(0, 6);
        for (int i = 0; i < 5; i++) {
            createCustomer(s, tag + " " + i);
        }
        getAs(s, "/api/v1/customers?q=" + tag + "&size=2&page=1&sort=name,desc")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].name").value(tag + " 2"));
        // tamanho maximo de pagina e limitado
        getAs(s, "/api/v1/customers?size=1000").andExpect(jsonPath("$.size").value(100));
        // ordenacao por campo nao permitido e rejeitada
        getAs(s, "/api/v1/customers?sort=cpf").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ORDENACAO_INVALIDA"));
    }

    @Test
    void desativacaoLogicaPreservaCliente() throws Exception {
        Session s = admin();
        long id = createCustomer(s, "Inativo " + UUID.randomUUID());
        postAs(s, "/api/v1/customers/" + id + "/deactivate", null).andExpect(jsonPath("$.active").value(false));
        getAs(s, "/api/v1/customers/" + id).andExpect(status().isOk());
        getAs(s, "/api/v1/customers?active=false&size=100").andExpect(status().isOk());
    }
}
