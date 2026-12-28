resource "azurerm_container_registry" "this" {
  name                = var.name
  resource_group_name = var.resource_group_name
  location            = var.location
  sku                 = "Basic"
  admin_enabled       = false # AKS puxa imagens via managed identity (AcrPull)
  tags                = var.tags
}
