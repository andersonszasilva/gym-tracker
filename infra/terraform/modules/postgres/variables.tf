variable "name" { type = string }
variable "resource_group_name" { type = string }
variable "location" { type = string }
variable "subnet_id" { type = string }
variable "private_dns_zone_id" { type = string }
variable "dns_link_id" {
  type        = string
  description = "Usado só para ordenar a criação após o link DNS↔VNet"
}
variable "admin_login" {
  type    = string
  default = "gymtrackeradmin"
}
variable "database_name" {
  type    = string
  default = "gymtracker"
}
variable "tags" { type = map(string) }
