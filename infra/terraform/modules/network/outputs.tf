output "vnet_id" { value = azurerm_virtual_network.this.id }
output "aks_subnet_id" { value = azurerm_subnet.aks.id }
output "postgres_subnet_id" { value = azurerm_subnet.postgres.id }
output "postgres_private_dns_zone_id" { value = azurerm_private_dns_zone.postgres.id }
# Força quem consome a zona a esperar o link com a VNet (exigido pelo flexible server).
output "postgres_dns_link_id" { value = azurerm_private_dns_zone_virtual_network_link.postgres.id }
