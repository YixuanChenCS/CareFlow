terraform {
  required_version = ">= 1.7.0"
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 6.0"
    }
  }
}
provider "google" {
  project = var.project_id
  region  = var.region
}
variable "project_id" { type = string }
variable "region" {
  type    = string
  default = "us-central1"
}
variable "zone" {
  type    = string
  default = "us-central1-a"
}
variable "admin_cidr" {
  type        = string
  description = "Administrator public IP in CIDR notation, e.g. 203.0.113.10/32"
}
resource "google_project_service" "apis" {
  for_each           = toset(["compute.googleapis.com", "container.googleapis.com", "dns.googleapis.com", "artifactregistry.googleapis.com", "pubsub.googleapis.com", "iam.googleapis.com"])
  service            = each.key
  disable_on_destroy = false
}
resource "google_compute_network" "careflow" {
  name                    = "careflow"
  auto_create_subnetworks = false
  depends_on              = [google_project_service.apis]
}
resource "google_compute_subnetwork" "careflow" {
  name                     = "careflow"
  network                  = google_compute_network.careflow.id
  ip_cidr_range            = "10.20.0.0/20"
  private_ip_google_access = true
  secondary_ip_range {
    range_name    = "pods"
    ip_cidr_range = "10.24.0.0/14"
  }
  secondary_ip_range {
    range_name    = "services"
    ip_cidr_range = "10.28.0.0/20"
  }
}
resource "google_compute_router" "careflow" {
  name    = "careflow"
  network = google_compute_network.careflow.id
}
resource "google_compute_router_nat" "careflow" {
  name                               = "careflow"
  router                             = google_compute_router.careflow.name
  nat_ip_allocate_option             = "AUTO_ONLY"
  source_subnetwork_ip_ranges_to_nat = "ALL_SUBNETWORKS_ALL_IP_RANGES"
}
resource "google_service_account" "nodes" { account_id = "careflow-nodes" }
resource "google_project_iam_member" "nodes" {
  for_each = toset(["roles/logging.logWriter", "roles/monitoring.metricWriter", "roles/artifactregistry.reader", "roles/container.defaultNodeServiceAccount"])
  project  = var.project_id
  role     = each.key
  member   = "serviceAccount:${google_service_account.nodes.email}"
}
resource "google_container_cluster" "careflow" {
  name                     = "careflow"
  location                 = var.zone
  network                  = google_compute_network.careflow.id
  subnetwork               = google_compute_subnetwork.careflow.id
  remove_default_node_pool = true
  initial_node_count       = 1
  deletion_protection      = true
  networking_mode          = "VPC_NATIVE"
  release_channel { channel = "REGULAR" }
  ip_allocation_policy {
    cluster_secondary_range_name  = "pods"
    services_secondary_range_name = "services"
  }
  private_cluster_config {
    enable_private_nodes    = true
    enable_private_endpoint = false
    master_ipv4_cidr_block  = "172.16.0.0/28"
  }
  master_authorized_networks_config {
    cidr_blocks {
      cidr_block   = var.admin_cidr
      display_name = "administrator"
    }
  }
  workload_identity_config { workload_pool = "${var.project_id}.svc.id.goog" }
  dns_config {
    cluster_dns       = "CLOUD_DNS"
    cluster_dns_scope = "CLUSTER_SCOPE"
  }
  depends_on = [google_project_service.apis]
}
resource "google_container_node_pool" "careflow" {
  name               = "careflow-workers"
  location           = var.zone
  cluster            = google_container_cluster.careflow.name
  initial_node_count = 2
  autoscaling {
    min_node_count = 2
    max_node_count = 4
  }
  node_config {
    machine_type    = "e2-standard-4"
    disk_size_gb    = 50
    service_account = google_service_account.nodes.email
    oauth_scopes    = ["https://www.googleapis.com/auth/cloud-platform"]
    workload_metadata_config { mode = "GKE_METADATA" }
  }
  management {
    auto_repair  = true
    auto_upgrade = true
  }
  depends_on = [google_project_iam_member.nodes, google_compute_router_nat.careflow]
}
resource "google_artifact_registry_repository" "careflow" {
  location      = var.region
  repository_id = "careflow"
  format        = "DOCKER"
  depends_on    = [google_project_service.apis]
}
resource "google_compute_address" "gateway" {
  name         = "careflow-gateway"
  address_type = "INTERNAL"
  subnetwork   = google_compute_subnetwork.careflow.id
  address      = "10.20.0.20"
}
resource "google_dns_managed_zone" "careflow" {
  name       = "careflow-private"
  dns_name   = "careflow.internal."
  visibility = "private"
  private_visibility_config {
    networks { network_url = google_compute_network.careflow.id }
  }
  depends_on = [google_project_service.apis]
}
resource "google_dns_record_set" "gateway" {
  name         = "api.careflow.internal."
  type         = "A"
  ttl          = 60
  managed_zone = google_dns_managed_zone.careflow.name
  rrdatas      = [google_compute_address.gateway.address]
}
resource "google_pubsub_topic" "patients" {
  name       = "patient-events"
  depends_on = [google_project_service.apis]
}
resource "google_pubsub_subscription" "analytics" {
  name                       = "analytics-events"
  topic                      = google_pubsub_topic.patients.id
  ack_deadline_seconds       = 30
  message_retention_duration = "604800s"
}
resource "google_service_account" "analytics" { account_id = "careflow-analytics" }
resource "google_pubsub_topic_iam_member" "publisher" {
  topic  = google_pubsub_topic.patients.name
  role   = "roles/pubsub.publisher"
  member = "serviceAccount:${google_service_account.analytics.email}"
}
resource "google_pubsub_subscription_iam_member" "subscriber" {
  subscription = google_pubsub_subscription.analytics.name
  role         = "roles/pubsub.subscriber"
  member       = "serviceAccount:${google_service_account.analytics.email}"
}
resource "google_service_account_iam_member" "workload_identity" {
  service_account_id = google_service_account.analytics.name
  role               = "roles/iam.workloadIdentityUser"
  member             = "serviceAccount:${var.project_id}.svc.id.goog[careflow/analytics]"
  depends_on         = [google_container_cluster.careflow]
}
output "image_registry" { value = "${var.region}-docker.pkg.dev/${var.project_id}/careflow" }
output "gateway_ip" { value = google_compute_address.gateway.address }
output "analytics_service_account" { value = google_service_account.analytics.email }
