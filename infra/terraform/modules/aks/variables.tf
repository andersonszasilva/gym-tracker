variable "name" { type = string }
variable "resource_group_name" { type = string }
variable "location" { type = string }
variable "subnet_id" { type = string }
variable "acr_id" { type = string }
variable "kubernetes_version" {
  type        = string
  default     = null
  description = "null = versão padrão da região"
}
variable "node_vm_size" {
  type    = string
  default = "Standard_B2s" # 2 vCPU / 4 GiB: mínimo para o system pool
}
variable "node_count" {
  type    = number
  default = 1
}
variable "tags" { type = map(string) }
