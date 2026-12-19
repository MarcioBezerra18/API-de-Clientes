package apiclientes.crm;

import apiclientes.cep.Endereco;

/** Cadastro imutável com o ID gerado pelo CRM, CPF normalizado e endereço obtido no subsistema de CEP. */
public record Cliente(long id, String nome, String cpf, Endereco endereco) {
}
