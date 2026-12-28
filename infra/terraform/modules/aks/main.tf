resource "azurerm_kubernetes_cluster" "this" {
  name                = "aks-${var.name}"
  resource_group_name = var.resource_group_name
  location            = var.location
  dns_prefix          = var.name
  kubernetes_version  = var.kubernetes_version
  sku_tier            = "Free"
  node_resource_group = "rg-${var.name}-aks-nodes"

  oidc_issuer_enabled       = true # base para Workload Identity no pós-MVP
  workload_identity_enabled = true

  default_node_pool {
    name                         = "system"
    vm_size                      = var.node_vm_size
    node_count                   = var.node_count
    vnet_subnet_id               = var.subnet_id
    os_disk_size_gb              = 30
    only_critical_addons_enabled = false # cluster de 1 nó: as apps rodam no pool system
    upgrade_settings {
      max_surge = "10%"
    }
  }

  # Node pools tradicionais (sem Node Auto Provisioning/Karpenter).
  node_provisioning_profile {
    mode = "Manual"
  }

  identity {
    type = "SystemAssigned"
  }

  network_profile {
    network_plugin      = "azure"
    network_plugin_mode = "overlay"
    load_balancer_sku   = "standard"
    service_cidr        = "172.16.0.0/16"
    dns_service_ip      = "172.16.0.10"
    pod_cidr            = "192.168.0.0/16"
  }

  # Add-on "application routing" (ingress NGINX gerenciado).
  web_app_routing {
    dns_zone_ids             = []
    default_nginx_controller = "External" # IP público
  }

  tags = var.tags

  lifecycle {
    ignore_changes = [default_node_pool[0].upgrade_settings]
  }
}

# Nós puxam imagens do ACR sem credenciais.
resource "azurerm_role_assignment" "acr_pull" {
  scope                            = var.acr_id
  role_definition_name             = "AcrPull"
  principal_id                     = azurerm_kubernetes_cluster.this.kubelet_identity[0].object_id
  skip_service_principal_aad_check = true
}

# Identidade do cluster gerencia LB/IPs na subnet própria.
resource "azurerm_role_assignment" "subnet_network_contributor" {
  scope                = var.subnet_id
  role_definition_name = "Network Contributor"
  principal_id         = azurerm_kubernetes_cluster.this.identity[0].principal_id
}
