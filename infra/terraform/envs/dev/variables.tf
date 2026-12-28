variable "subscription_id" {
  type = string
}

variable "location" {
  type    = string
  default = "brazilsouth"
}

variable "acr_name" {
  type        = string
  default     = "acrgymtrackerdev"
  description = "Precisa ser globalmente único; adicione um sufixo se já existir"
}

variable "aks_node_vm_size" {
  type    = string
  default = "Standard_B2s"
}

variable "budget_amount" {
  type        = number
  default     = 50
  description = "Orçamento mensal do resource group, na moeda da assinatura"
}

variable "budget_contact_emails" {
  type        = list(string)
  description = "Quem recebe os alertas de 50/80/100% do orçamento"
}
