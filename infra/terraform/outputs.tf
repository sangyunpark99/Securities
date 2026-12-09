output "public_ips" {
  value = { for name, instance in aws_instance.node : name => instance.public_ip }
}

output "instance_ids" {
  value = { for name, instance in aws_instance.node : name => instance.id }
}

output "grafana_url" {
  value = "http://${aws_instance.node["loadgen"].public_ip}:3000"
}

output "prometheus_url" {
  value = "http://${aws_instance.node["loadgen"].public_ip}:9090"
}

output "client_url" {
  value = "http://${aws_instance.node["client"].public_ip}"
}
