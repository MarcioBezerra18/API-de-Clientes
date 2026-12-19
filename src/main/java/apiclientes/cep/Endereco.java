package apiclientes.cep;

import com.fasterxml.jackson.annotation.JsonGetter;

/**
 * Dados de endereço devolvidos pelo ViaCEP e armazenados no cadastro do cliente.
 * CEP e códigos são textos para preservar zeros iniciais e campos vazios.
 */
public record Endereco(String cep, String logradouro, String complemento, String unidade,
		String bairro, String localidade, String uf, String estado, String regiao,
		String ibge, String gia, String ddd, String siafi) {

	/** Preserva o campo cidade no JSON da API como alias de localidade. */
	@JsonGetter("cidade")
	public String cidade() {
		return localidade;
	}
}
