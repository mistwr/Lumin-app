# LUMIN 1

O modelo de IA da LUMIN AI: um Gemma 3 1B afinado em português de Portugal para o LUMIN AI Launcher. Corre no próprio telemóvel, sem internet.

## O que aprende

- **Ferramentas do launcher** com a linha exata `FERRAMENTA: nome | argumento`: abrir apps, ligar, SMS, alarmes, temporizadores, lembretes, tempo, bateria, desenhar, fotos, histórias e pesquisar na internet.
- **Quando não usar ferramentas:** conversa, receitas, contas, textos e explicações.
- **Usar os resultados:** responder a partir dos resultados de pesquisa e da bateria que a app lhe devolve, e admitir quando não encontra nada.
- **Tom LUMIN:** respostas curtas, simpáticas, a tratar por "tu", em português de Portugal (telemóvel, ecrã…).

O texto dos prompts é igual ao que a app envia (`LuminBrain.SYSTEM` e `Agent.systemPrompt`), tal como o formato Gemma de `LuminBrain.buildPrompt`.

## Ficheiros

| Ficheiro | Para quê |
| --- | --- |
| `gerar_dados.py` | Gera `data/train.jsonl` e `data/valid.jsonl` (`python3 gerar_dados.py`). |
| `data/*.jsonl` | Conversas no formato `messages` (system/user/assistant). |
| `LUMIN1_treino.ipynb` | Colab: treino LoRA numa GPU T4 grátis, teste, conversão para `.task` e envio para o Hugging Face. |

## Passos

1. Na conta Hugging Face **Miguelfer**, aceita a licença do `google/gemma-3-1b-it`.
2. Abre `LUMIN1_treino.ipynb` no Google Colab (GPU T4) e põe o token do Hugging Face nos *Secrets*, com o nome `HF_TOKEN`.
3. Corre as células por ordem. No fim, o modelo fica em `Miguelfer/lumin-brain/lumin1-1b-int8.task`.
4. Avisa o Claude: junta o LUMIN 1 à lista de cérebros do launcher (`LuminBrain.MODELS`) com esse link e publica uma versão nova.

## Melhorar

- Acrescenta exemplos ao `gerar_dados.py`, sobretudo conversas reais em que o LUMIN se enganou, e volta a treinar.
- Para um modelo mais esperto, troca a base pelo Qwen2.5 1.5B (licença Apache 2.0). A conversão para `.task` é mais trabalhosa, porque o tokenizer tem de ser convertido para SentencePiece.

## Licença

Derivado do Gemma 3 (Google), distribuído segundo os [Gemma Terms of Use](https://ai.google.dev/gemma/terms). O ficheiro `GEMMA_TERMS.txt` vai junto com o modelo publicado.
