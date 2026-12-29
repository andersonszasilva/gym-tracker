# Gym Tracker — Estimativa de custo do backend na Azure

> Estimativa feita em **29/12/2026** com os preços de lista da [API de preços da Azure](https://prices.azure.com/api/retail/prices) (pagamento por uso, sem desconto e sem impostos). Ver também [INFRAESTRUTURA.md](INFRAESTRUTURA.md).

## 1. Premissas

- **Um usuário só.** Uso de poucas horas por semana, alguns MB de dados por mês. O tráfego é desprezível e não muda a conta.
- **A infraestrutura é a do Terraform** em `infra/terraform/`, no tamanho mínimo que ele já define:

  | Recurso | Configuração |
  |---------|--------------|
  | AKS | control plane tier Free, 1 nó `Standard_D2als_v7` (2 vCPU / 4 GiB), disco do SO de 30 GiB |
  | Ingress | add-on application routing (NGINX), com IP público próprio |
  | PostgreSQL | Flexible Server `B_Standard_B1ms` (1 vCPU / 2 GiB), 32 GiB de storage, backup de 7 dias |
  | ACR | Basic |
  | Rede | VNet, 2 subnets, 1 zona DNS privada |
  | State do Terraform | 1 Storage Account LRS (poucos KB) |

- **Um mês tem 730 horas.** Valores em reais são os preços em BRL que a própria Microsoft publica (equivalem a cerca de R$ 5,87 por dólar). Valores em dólar ficam entre parênteses.
- **Monitoramento desligado.** O Container Insights/Log Analytics cobra por GB ingerido e fica fora da conta.

## 2. Custo mensal — Brazil South (região escolhida)

| Item | Como é cobrado | R$/mês | (US$/mês) |
|------|----------------|-------:|----------:|
| Nó do AKS `D2als_v7`⁴ | R$ 0,7572/h | 552,76 | (94,17) |
| Disco do SO do nó (Premium SSD P4, 32 GiB)¹ | fixo por mês | 53,54 | (9,12) |
| Load Balancer Standard (até 5 regras)² | R$ 0,1467/h | 107,09 | (18,25) |
| 2 IPs públicos estáticos (saída do cluster e ingress) | R$ 0,0293/h cada | 42,78 | (7,30) |
| ACR Basic (inclui 10 GB de imagens) | R$ 0,9779/dia | 29,74 | (5,07) |
| PostgreSQL `B1ms`: processamento | R$ 0,2054/h | 149,94 | (25,55) |
| PostgreSQL: storage de 32 GiB | R$ 1,2826/GB | 41,04 | (6,99) |
| PostgreSQL: backup (até 32 GiB) | grátis até o tamanho do storage | 0,00 | (0,00) |
| Zona DNS privada | US$ 0,50 por zona | ≈ 2,94 | (0,50) |
| Control plane do AKS (tier Free), VNet, Budget | grátis | 0,00 | (0,00) |
| Tráfego de saída | 100 GB/mês grátis | 0,00 | (0,00) |
| Storage do tfstate | centavos | ≈ 0,01 | (0,00) |
| **Total, sem nenhum benefício** | | **≈ 980** | **(≈ 167)** |
| **Total com o PostgreSQL grátis (primeiros 12 meses)**³ | | **≈ 789** | **(≈ 134)** |

¹ O `D2als_v7` não tem disco temporário para usar como disco efêmero, então o AKS usa um disco gerenciado. Para nós com suporte a Premium, o padrão é Premium SSD, e 30 GiB cai na faixa P4.
² O AKS cria uma regra de saída e o ingress cria as regras das portas 80 e 443. São 3 regras, dentro das 5 que o preço por hora já inclui.
³ A conta Free inclui, por 12 meses, 750 h/mês de PostgreSQL Flexible Server `B1ms`, mais 32 GB de storage e 32 GB de backup. Isso cobre um servidor ligado o mês inteiro.
⁴ A estimativa original usava o `Standard_B2s` (R$ 0,3945/h, total ≈ R$ 524 com o banco grátis). No primeiro `terraform apply` (29/12/2026), a Azure recusou a série B para AKS nesta assinatura em Brazil South (`The VM size of Standard_B2s is not allowed in your subscription`). O `D2als_v7` é o tamanho mais barato liberado com 2 vCPU e 4 GiB, o mínimo do system pool.

### Para onde vai o dinheiro

O banco sai grátis no primeiro ano. Sobram cerca de **R$ 789/mês**, e quase tudo é custo do AKS:

| Grupo | R$/mês | Parte do total |
|-------|-------:|---------------:|
| Nó do AKS + disco | 606,30 | 77% |
| Load Balancer + IPs públicos | 149,87 | 19% |
| ACR + DNS + tfstate | 32,69 | 4% |

O Load Balancer e os IPs (~R$ 150) são **fixos**. São cobrados mesmo com o cluster parado, enquanto o cluster existir.

## 3. Mesma infraestrutura em East US 2

Para comparar: a VM e o banco são bem mais baratos nos EUA. Esta tabela ainda usa o `B2s`; confira se a assinatura libera a série B para AKS em East US 2 antes de mudar de região. Load Balancer, IP público e ACR custam o mesmo.

| Item | Brazil South (R$) | East US 2 (R$) |
|------|------------------:|---------------:|
| Nó (`D2als_v7` aqui, `B2s` lá) | 552,76 | 178,27 |
| Disco P4 | 53,54 | 28,18 |
| Load Balancer + 2 IPs | 149,87 | 149,87 |
| ACR + DNS | 32,68 | 32,68 |
| PostgreSQL `B1ms` + 32 GiB | 190,98 | 94,45 |
| **Total sem benefício** | **≈ 980** | **≈ 483** (US$ 82) |
| **Total com o PostgreSQL grátis** | **≈ 789** | **≈ 389** (US$ 66) |

Para um usuário só, a latência maior até os EUA (~120–150 ms a mais por requisição) não atrapalha o app. Mudar de região é só trocar `location` no `terraform.tfvars`.

## 4. Como gastar menos sem mudar a arquitetura

| Medida | Efeito estimado (Brazil South) |
|--------|-------------------------------|
| **Parar o cluster quando não estiver usando** (`az aks stop` / `az aks start`, alguns minutos para subir) | O nó deixa de ser cobrado (R$ 0,76/h). Ligado ~40 h/mês, só para treinar: o mês sai em **≈ R$ 266** com o banco grátis. O disco, o Load Balancer e os IPs devem continuar sendo cobrados (confira na primeira fatura). |
| **Parar o PostgreSQL** (`az postgres flexible-server stop`) | Só depois dos 12 meses grátis, quando o processamento passa a ser cobrado (R$ 0,21/h). A Azure religa o servidor sozinha depois de 7 dias parado. O storage continua sendo cobrado. |
| **Disco do SO Standard SSD** (`os_disk_type`/SKU no node pool) | E4 em vez de P4: cerca de R$ 27 a menos por mês. |
| **Trocar a região para East US 2** | Com o `B2s`, cerca de R$ 400/mês a menos, se a série B estiver liberada lá. Exige recriar o banco e a rede. |
| **Budget de R$/US$ 50** que já está no Terraform | Não reduz custo, só avisa. Com o valor atual, o alerta de 100% dispara já nos primeiros dias. Ajuste `budget_amount` para o total esperado. |

## 5. Conta Free: o que acontece mês a mês

1. **Primeiros 30 dias.** O crédito inicial (US$ 200) paga o que não é grátis. Um mês inteiro de Brazil South (~US$ 134, ≈ US$ 4,50/dia) cabe nesse crédito.
2. **Depois de 30 dias.** A assinatura precisa virar pagamento por uso (*pay-as-you-go*), senão os recursos pagos são desativados. Os serviços "12 meses grátis", como o PostgreSQL `B1ms`, continuam grátis.
3. **Depois de 12 meses.** O PostgreSQL passa a ser cobrado (~R$ 191/mês em Brazil South).

Antes do `terraform apply`, confirme na [calculadora de preços](https://azure.microsoft.com/pricing/calculator/) e na página da conta Free. Preços e benefícios mudam, e a fatura pode ter impostos que não estão aqui.

## 6. Alternativa mais barata (fora da especificação atual)

O AKS é o que mais pesa. Ele foi escolhido para seguir a especificação, não porque um usuário só precise dele. Se o custo for decisivo, há opções com o mesmo banco e a mesma imagem Docker. Elas não estão implementadas e exigiriam mudar o Terraform e o deploy.

| Opção | Custo estimado para 1 usuário | Comentário |
|-------|-------------------------------|------------|
| **Azure Container Apps** (plano de consumo, escala a zero) + PostgreSQL `B1ms` | Perto de **R$ 30/mês** no primeiro ano (só o ACR). Com as imagens no GitHub Container Registry, perto de zero. | A cota grátis mensal do Container Apps cobre com folga um usuário só. A primeira requisição depois de um tempo parado demora alguns segundos (partida a frio do Spring Boot). Não precisa de Load Balancer nem de nó. |
| **VM pequena da conta Free** rodando a API com Docker | Grátis por 12 meses (750 h/mês) | As VMs grátis têm só 1 GiB de RAM, pouco para o Spring Boot com folga. A manutenção da VM fica com você. |

Recomendação: para aprender e mostrar Kubernetes, siga com o AKS e pare o cluster fora do horário de uso. Se o objetivo for só deixar o app no ar pelo menor preço, o Container Apps é a melhor troca.
