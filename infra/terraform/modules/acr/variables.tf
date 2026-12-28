variable "name" {
  type        = string
  description = "Nome global e único, só letras minúsculas e números (5-50)"
}
variable "resource_group_name" { type = string }
variable "location" { type = string }
variable "tags" { type = map(string) }
