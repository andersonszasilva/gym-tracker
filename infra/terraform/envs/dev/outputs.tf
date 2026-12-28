output "resource_group_name" { value = azurerm_resource_group.this.name }
output "aks_name" { value = module.aks.name }
output "acr_name" { value = module.acr.name }
output "acr_login_server" { value = module.acr.login_server }
output "postgres_fqdn" { value = module.postgres.fqdn }
output "postgres_database" { value = module.postgres.database_name }
output "postgres_admin_login" { value = module.postgres.admin_login }
output "postgres_admin_password" {
  value     = module.postgres.admin_password
  sensitive = true
}
output "jdbc_url" {
  value = "jdbc:postgresql://${module.postgres.fqdn}:5432/${module.postgres.database_name}?sslmode=require"
}
