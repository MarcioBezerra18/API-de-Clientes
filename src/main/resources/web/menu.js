"use strict";

// Este arquivo liga os controles do index.html às rotas da API.
// Os cadastros ficam no servidor. A página consulta os dados e atualiza a interface.

// Cada par associa uma chave do JSON do endereço ao rótulo exibido no navegador.
const camposEndereco = [
	["cep", "CEP"], ["logradouro", "Logradouro"], ["complemento", "Complemento"],
	["unidade", "Unidade"], ["bairro", "Bairro"], ["localidade", "Cidade"],
	["uf", "UF"], ["estado", "Estado"], ["regiao", "Região"], ["ibge", "IBGE"],
	["gia", "GIA"], ["ddd", "DDD"], ["siafi", "SIAFI"],
];

// Referências aos elementos do HTML usados na listagem, na busca e nos diálogos.
const lista = document.querySelector("#lista");
const quadro = document.querySelector("#quadro");
const estadoLista = document.querySelector("#estado-lista");
const mensagemClientes = document.querySelector("#mensagem-clientes");
const modeloLinha = document.querySelector("#linha-cliente");
const campoBusca = document.querySelector("#busca-id");
const limparBusca = document.querySelector("#limpar-busca");
const editor = document.querySelector("#editor");
const formularioCliente = document.querySelector("#formulario-cliente");
const campoNome = document.querySelector("#nome-cliente");
const campoCpf = document.querySelector("#cpf-cliente");
const campoCep = document.querySelector("#cep-cliente");
const salvar = document.querySelector("#salvar");
const cancelar = document.querySelector("#cancelar-editor");
const mensagemEditor = document.querySelector("#mensagem-editor");
const detalhes = document.querySelector("#detalhes");

function mascararCpf(valor) {
	const numeros = (valor || "").replace(/\D/g, "").slice(0, 11);
	if (numeros.length <= 3) return numeros;
	if (numeros.length <= 6) return numeros.replace(/(\d{3})(\d+)/, "$1.$2");
	if (numeros.length <= 9) return numeros.replace(/(\d{3})(\d{3})(\d+)/, "$1.$2.$3");
	return numeros.replace(/(\d{3})(\d{3})(\d{3})(\d{2})/, "$1.$2.$3-$4");
}

// Um ID nulo indica cadastro novo. Um ID preenchido indica edição de um cliente existente.
let idEmEdicao = null;
// Guarda o controlador da busca mais recente para cancelar uma consulta anterior.
let consultaLista;

// fetch() chama a API HTTP na mesma origem da página. As ações do menu usam
// caminhos como /clientes e /ceps/01001000 e recebem os dados em JSON.
async function requisitar(caminho, opcoes) {
	let resposta;
	try {
		resposta = await fetch(caminho, opcoes);
	} catch (erro) {
		if (erro.name === "AbortError") throw erro;
		throw new Error("Falha de conexão com a API.");
	}
	// O DELETE retorna 204 com corpo vazio. A função termina antes da leitura do JSON.
	if (resposta.status === 204) return;

	// fetch() entrega respostas 4xx e 5xx normalmente. resposta.ok identifica o sucesso.
	const dados = await resposta.json();
	if (!resposta.ok) throw new Error(dados.erro || "A API recusou a operação.");
	return dados;
}

// Preenche a área de feedback e aplica o estilo de erro quando necessário.
function mensagem(elemento, texto = "", erro = false) {
	elemento.textContent = texto;
	elemento.classList.toggle("erro", erro);
}

// Dá um rótulo visual aos campos vazios, como a unidade de alguns endereços.
function campo(valor) {
	return valor || "Não informado";
}

// Monta uma lista de rótulos (dt) e valores (dd) para o endereço completo.
// textContent insere os valores da API como texto. O resultado serve às duas telas de endereço.
function exibirEndereco(elemento, endereco) {
	const linhas = camposEndereco.map(([chave, rotulo]) => {
		const grupo = document.createElement("div");
		const termo = document.createElement("dt");
		const valor = document.createElement("dd");
		termo.textContent = rotulo;
		valor.textContent = campo(endereco[chave]);
		grupo.append(termo, valor);
		return grupo;
	});
	elemento.replaceChildren(...linhas);
}

// Copia o template do HTML para cada cliente e liga os botões ao registro daquela linha.
function montarLinha(cliente) {
	const linha = modeloLinha.content.firstElementChild.cloneNode(true);
	const endereco = cliente.endereco;
	linha.querySelector("[data-nome]").textContent = cliente.nome;
	linha.querySelector("[data-cpf]").textContent = "CPF " + mascararCpf(cliente.cpf);
	linha.querySelector("[data-id]").textContent = "ID " + cliente.id;
	linha.querySelector("[data-logradouro]").textContent = campo(endereco.logradouro);
	linha.querySelector("[data-local]").textContent = [endereco.bairro, endereco.localidade + "/" + endereco.uf]
		.filter(Boolean).join(" · ");
	linha.querySelector("[data-cep]").textContent = "CEP " + endereco.cep;
	linha.querySelector("[data-regiao]").textContent = campo(endereco.regiao);
	linha.querySelector("[data-codigos]").textContent =
		"DDD " + campo(endereco.ddd) + " · SIAFI " + campo(endereco.siafi);
	linha.querySelector("[data-detalhes]").addEventListener("click", () => abrirDetalhes(cliente));
	linha.querySelector("[data-editar]").addEventListener("click", () => abrirEditor(cliente));
	linha.querySelector("[data-excluir]").addEventListener("click", (evento) =>
		excluirCliente(cliente, evento.currentTarget));
	return linha;
}

// GET /clientes lista todos os registros. GET /clientes/{id} busca um único cadastro.
async function carregarClientes(id = "", texto = "") {
	// Uma busca nova cancela a anterior para que uma resposta atrasada não troque a lista.
	consultaLista?.abort();
	const chamada = new AbortController();
	consultaLista = chamada;
	limparBusca.hidden = !id;
	quadro.hidden = true;
	estadoLista.hidden = true;
	mensagem(mensagemClientes, "Carregando clientes…");

	try {
		const rota = id ? "/clientes/" + encodeURIComponent(id) : "/clientes";
		const dados = await requisitar(rota, { signal: chamada.signal });
		if (chamada.signal.aborted) return;
		// Coloca o resultado individual em uma lista para reutilizar a montagem das linhas.
		const clientes = id ? [dados] : dados;
		lista.replaceChildren(...clientes.map(montarLinha));
		quadro.hidden = clientes.length === 0;
		estadoLista.hidden = clientes.length > 0;
		mensagem(mensagemClientes, texto);
	} catch (erro) {
		if (!chamada.signal.aborted) mensagem(mensagemClientes, erro.message, true);
	}
}

// Abre o mesmo formulário com campos vazios para cadastrar ou preenchidos para editar.
function abrirEditor(cliente) {
	idEmEdicao = cliente?.id ?? null;
	document.querySelector("#titulo-editor").textContent = cliente ? "Editar cliente" : "Adicionar cliente";
	campoNome.value = cliente?.nome ?? "";
	campoCpf.value = mascararCpf(cliente?.cpf);
	campoCep.value = cliente?.endereco.cep ?? "";
	mensagem(mensagemEditor);
	editor.showModal();
}

// Usa o endereço já carregado na listagem para abrir os detalhes do cliente.
function abrirDetalhes(cliente) {
	const titulo = document.querySelector("#titulo-detalhes");
	titulo.textContent = cliente.nome;
	document.querySelector("#id-detalhes").textContent = "ID " + cliente.id;
	document.querySelector("#cpf-detalhes").textContent = "CPF " + mascararCpf(cliente.cpf);
	exibirEndereco(document.querySelector("#endereco-cliente"), cliente.endereco);
	detalhes.showModal();
	titulo.focus();
}

campoCpf.addEventListener("input", () => {
	campoCpf.value = mascararCpf(campoCpf.value);
});

// Após confirmar o DELETE, busca novamente a lista para refletir a exclusão.
async function excluirCliente(cliente, botao) {
	if (!window.confirm("Excluir o cadastro de " + cliente.nome + "?")) return;
	botao.disabled = true;
	try {
		await requisitar("/clientes/" + cliente.id, { method: "DELETE" });
		campoBusca.value = "";
		await carregarClientes("", "Cliente excluído.");
	} catch (erro) {
		mensagem(mensagemClientes, erro.message, true);
		botao.disabled = false;
	}
}

// Os botões com data-tela alternam entre a listagem e a consulta de CEP.
for (const aba of document.querySelectorAll("[data-tela]")) {
	aba.addEventListener("click", () => {
		document.querySelector("[aria-current='page']").removeAttribute("aria-current");
		aba.setAttribute("aria-current", "page");
		document.querySelector("#clientes").hidden = aba.dataset.tela !== "clientes";
		document.querySelector("#consulta").hidden = aba.dataset.tela !== "consulta";
		document.querySelector("#titulo-" + aba.dataset.tela).focus();
	});
}

document.querySelector("#adicionar").addEventListener("click", () => abrirEditor());
cancelar.addEventListener("click", () => editor.close());
// Impede fechar o editor pela tecla Esc enquanto o envio está em andamento.
editor.addEventListener("cancel", (evento) => {
	if (salvar.disabled) evento.preventDefault();
});

// preventDefault() mantém a página aberta para que o JavaScript controle a busca.
document.querySelector("#busca").addEventListener("submit", (evento) => {
	evento.preventDefault();
	carregarClientes(campoBusca.value.trim());
});

limparBusca.addEventListener("click", () => {
	campoBusca.value = "";
	carregarClientes();
	campoBusca.focus();
});

// O formulário envia nome, CPF e CEP em JSON. POST cria um cliente e PUT atualiza o ID em edição.
formularioCliente.addEventListener("submit", async (evento) => {
	evento.preventDefault();
	const editando = idEmEdicao !== null;
	const caminho = editando ? "/clientes/" + idEmEdicao : "/clientes";
	// Bloqueia as ações do editor durante o envio para evitar pedidos duplicados.
	salvar.disabled = cancelar.disabled = true;
	mensagem(mensagemEditor, "Salvando…");
	try {
		await requisitar(caminho, {
			method: editando ? "PUT" : "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify({
				nome: campoNome.value.trim(),
				cpf: campoCpf.value.trim(),
				cep: campoCep.value.trim(),
			}),
		});
		editor.close();
		campoBusca.value = "";
		await carregarClientes("", editando ? "Cliente atualizado." : "Cliente cadastrado.");
	} catch (erro) {
		mensagem(mensagemEditor, erro.message, true);
	} finally {
		salvar.disabled = cancelar.disabled = false;
	}
});

// GET /ceps/{cep} consulta o endereço diretamente por meio da integração com o ViaCEP.
document.querySelector("#consulta-cep").addEventListener("submit", async (evento) => {
	evento.preventDefault();
	const cep = document.querySelector("#cep-consulta").value.trim();
	const mensagemCep = document.querySelector("#mensagem-cep");
	const endereco = document.querySelector("#endereco-consultado");
	const botao = evento.currentTarget.querySelector("button[type='submit']");
	botao.disabled = true;
	mensagem(mensagemCep, "Consultando o ViaCEP…");
	endereco.hidden = true;
	try {
		const dados = await requisitar("/ceps/" + encodeURIComponent(cep));
		exibirEndereco(endereco, dados);
		endereco.hidden = false;
		mensagem(mensagemCep);
	} catch (erro) {
		mensagem(mensagemCep, erro.message, true);
	} finally {
		botao.disabled = false;
	}
});

// O script é carregado com defer no HTML. Ao executar, a tabela já existe na página.
carregarClientes();
