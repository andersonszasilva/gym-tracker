resource "random_password" "admin" {
  length           = 32
  special          = true
  override_special = "_-.~" # evita caracteres problemáticos em URLs JDBC
}

resource "azurerm_postgresql_flexible_server" "this" {
  name                          = "psql-${var.name}"
  resource_group_name           = var.resource_group_name
  location                      = var.location
  version                       = "16"
  sku_name                      = "B_Standard_B1ms" # coberto pelos 12 meses grátis
  storage_mb                    = 32768             # 32 GiB: limite do free tier
  backup_retention_days         = 7
  geo_redundant_backup_enabled  = false
  delegated_subnet_id           = var.subnet_id
  private_dns_zone_id           = var.private_dns_zone_id
  public_network_access_enabled = false
  administrator_login           = var.admin_login
  administrator_password        = random_password.admin.result
  tags                          = var.tags

  # A zona é escolhida pelo Azure; não recriar o servidor por causa disso.
  lifecycle {
    ignore_changes = [zone]
  }

  depends_on = [var.dns_link_id]
}

resource "azurerm_postgresql_flexible_server_database" "app" {
  name      = var.database_name
  server_id = azurerm_postgresql_flexible_server.this.id
  charset   = "UTF8"
  collation = "en_US.utf8"
}
