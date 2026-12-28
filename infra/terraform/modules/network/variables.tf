variable "name" {
  type        = string
  description = "Sufixo dos nomes, ex.: gymtracker-dev"
}
variable "resource_group_name" { type = string }
variable "location" { type = string }
variable "address_space" {
  type    = string
  default = "10.10.0.0/16"
}
variable "tags" { type = map(string) }
