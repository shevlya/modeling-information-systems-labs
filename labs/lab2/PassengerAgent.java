import jade.core.Agent;
import jade.core.AID;
import jade.core.behaviours.*;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import jade.domain.DFService;
import jade.domain.FIPAException;
import jade.domain.FIPAAgentManagement.DFAgentDescription;
import jade.domain.FIPAAgentManagement.ServiceDescription;

public class PassengerAgent extends Agent {
    private String destination;
    private int requiredTime;
    private int budget;
    
    private AID bestRoute;
    private int bestTime;
    private int bestPrice;
    private boolean hasRoute = false;

    protected void setup() {
        System.out.println("Hallo! Passenger-agent " + getAID().getName() + " is ready.");

        Object[] args = getArguments();
        if (args != null && args.length >= 3) {
            destination = (String) args[0];
            requiredTime = Integer.parseInt((String) args[1]);
            budget = Integer.parseInt((String) args[2]);
            
            System.out.println("Destination: " + destination);
            System.out.println("Required time: " + requiredTime + " hours");
            System.out.println("Budget: " + budget);

            DFAgentDescription dfd = new DFAgentDescription();
            dfd.setName(getAID());
            ServiceDescription sd = new ServiceDescription();
            sd.setType("Passenger");
            sd.setName("JADE-passenger-route");
            dfd.addServices(sd);
            try {
                DFService.register(this, dfd);
            } catch (FIPAException fe) {
                fe.printStackTrace();
            }

            addBehaviour(new RouteProposalsServer());
        } else {
            System.out.println("Passenger-agent " + getAID().getName() + " was refused - no parameters");
            doDelete();
        }
    }

    private class RouteProposalsServer extends CyclicBehaviour {
        public void action() {
            MessageTemplate mt = MessageTemplate.MatchPerformative(ACLMessage.PROPOSE);
            ACLMessage msg = myAgent.receive(mt);
            
            if (msg != null) {
                String[] params = msg.getContent().split(";");
                String routeDest = params[0];
                int routeTime = Integer.parseInt(params[1]);
                int routePrice = Integer.parseInt(params[2]);

                ACLMessage reply = msg.createReply();

                if (routeDest.equals(destination) && 
                    routeTime <= requiredTime && 
                    routePrice <= budget) {
                    
                    if (!hasRoute || routeTime < bestTime) {
                        if (hasRoute && bestRoute != null) {
                            ACLMessage rejectOld = new ACLMessage(ACLMessage.REFUSE);
                            rejectOld.addReceiver(bestRoute);
                            rejectOld.setContent("Better route found");
                            myAgent.send(rejectOld);
                        }

                        reply.setPerformative(ACLMessage.ACCEPT_PROPOSAL);
                        reply.setContent(destination + ";" + routeTime + ";" + routePrice);
                        
                        bestRoute = msg.getSender();
                        bestTime = routeTime;
                        bestPrice = routePrice;
                        hasRoute = true;
                        
                        System.out.println(getAID().getName() + " accepted route " + 
                            msg.getSender().getLocalName() + 
                            " (time: " + routeTime + "h, price: " + routePrice + ")");
                    } else {
                        reply.setPerformative(ACLMessage.REJECT_PROPOSAL);
                        reply.setContent("Already have better route");
                    }
                } else {
                    reply.setPerformative(ACLMessage.REJECT_PROPOSAL);
                    reply.setContent("Route doesn't match requirements");
                }
                
                myAgent.send(reply);
            } else {
                block();
            }
        }
    }

    protected void takeDown() {
        try {
            DFService.deregister(this);
        } catch (FIPAException fe) {
            fe.printStackTrace();
        }
        System.out.println("Passenger-agent " + getAID().getName() + " terminating.");
    }
}