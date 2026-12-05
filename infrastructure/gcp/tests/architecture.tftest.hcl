mock_provider "google" {}
variables {
  project_id = "careflow-test"
  admin_cidr = "203.0.113.10/32"
}
run "network_and_identity_plan" {
  command = plan
  assert {
    condition = google_container_cluster.careflow.private_cluster_config[0].enable_private_nodes
    error_message = "Worker nodes must remain private."
  }
  assert {
    condition = google_container_cluster.careflow.workload_identity_config[0].workload_pool == "careflow-test.svc.id.goog"
    error_message = "Workload Identity must use the selected project."
  }
  assert {
    condition = google_container_node_pool.careflow.autoscaling[0].max_node_count > google_container_node_pool.careflow.autoscaling[0].min_node_count
    error_message = "Node pool must accommodate HPA expansion."
  }
}
