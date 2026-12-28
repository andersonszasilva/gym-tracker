# Configuração parcial: os valores vêm de backend.hcl (gerado pelo output do bootstrap).
#   terraform init -backend-config=backend.hcl
terraform {
  backend "azurerm" {}
}
